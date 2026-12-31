#requires -Version 5.1
# Un projet Compose neuf par passage. Aucun effacement, aucune réinitialisation.
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projet = 'edu-e06-' + [guid]::NewGuid().ToString('N')
$racine = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$compose = @('compose','-f',(Join-Path $racine 'compose.yaml'),'-p',$projet)
$ancien = @{}
$travaux = @()
$etape = 'initialisation'
$demarre = $false
$barriere = $null

function Invoke-EduSql([string] $Sql) {
    $sortie = & docker @compose exec -T db psql -XAt -v ON_ERROR_STOP=1 -U edudrive -d edudrive -c $Sql 2>$null
    if ($LASTEXITCODE -ne 0 -or @($sortie).Count -ne 1) { throw 'SQL' }
    return $sortie
}

try {
    foreach ($nom in 'POSTGRES_PASSWORD','EDUDRIVE_DEMO_PASSWORD','EDUDRIVE_PORT','EDUDRIVE_TOTP_SECRET') {
        $ancien[$nom] = [Environment]::GetEnvironmentVariable($nom,'Process')
    }
    $env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
    $env:EDUDRIVE_DEMO_PASSWORD = [guid]::NewGuid().ToString('N')
    $env:EDUDRIVE_TOTP_SECRET = [guid]::NewGuid().ToString('N').Replace('0','A').Replace('1','B').Replace('8','C').Replace('9','D').ToUpperInvariant()
    $env:EDUDRIVE_PORT = '0'
    $etape = 'démarrage Docker Compose'
    Write-Host "Pile locale isolée $projet"
    $demarre = $true
    $ErrorActionPreference = 'Continue' # Compose écrit sa progression sur stderr sous Windows PowerShell.
    & docker @compose up -d --build --wait --wait-timeout 180 *> $null
    $ErrorActionPreference = 'Stop'
    if ($LASTEXITCODE -ne 0) { throw 'Compose' }
    $adresse = & docker @compose port api 8080 2>$null
    if ($LASTEXITCODE -ne 0 -or $adresse -notmatch '^127\.0\.0\.1:(\d+)$') { throw 'Port' }
    $api = "http://$adresse"

    $etape = 'connexion élève'
    $login = @{contact='eleve1@demo.test'; motDePasse=$env:EDUDRIVE_DEMO_PASSWORD} | ConvertTo-Json -Compress
    $session = Invoke-RestMethod "$api/auth/connexion" -Method Post -ContentType application/json -Body $login -TimeoutSec 20
    if ($session.role -ne 'ELEVE' -or !$session.accessToken) { throw 'Compte' }
    $eleve = [long]$session.id
    $auth = @{Authorization="Bearer $($session.accessToken)"}
    $etape = 'solde initial de 120 minutes'
    $forfait = Invoke-RestMethod "$api/moi/forfait" -Headers $auth -TimeoutSec 20
    $initial = Invoke-EduSql "SELECT solde FROM forfait WHERE eleve_id=$eleve"
    if ($initial -ne '120' -or $forfait.soldeMinutes -ne 120) { throw 'Solde' }
    Write-Host "Élève $eleve | solde initial SQL et API : $initial min"

    # Le serveur applique son délai configuré dans le fuseau de l'école.
    $etape = 'sélection du créneau disponible'
    $offres = Invoke-RestMethod "$api/creneaux?dureeMinutes=60" -Headers $auth -TimeoutSec 20
    $c = $offres | Where-Object {
        $_.disponible -and $_.dureeMinutes -eq 60 -and $_.debut.Substring(0,10) -le $forfait.finValidite
    } | Sort-Object debut,id | Select-Object -First 1
    if (!$c) { throw 'Aucun créneau' }
    $id = [long]$c.id
    Write-Host "Créneau $id | $($c.debut) | 60 min"

    $etape = 'envoi simultané des réservations'
    Add-Type -AssemblyName System.Net.Http
    $barriere = [System.Threading.Barrier]::new(2)
    $envoi = {
        param($Url,$Token,$Json,$Depart)
        $ErrorActionPreference = 'Stop'
        $client = [System.Net.Http.HttpClient]::new()
        $client.Timeout = [TimeSpan]::FromSeconds(30)
        $client.DefaultRequestHeaders.Authorization = [System.Net.Http.Headers.AuthenticationHeaderValue]::new('Bearer',$Token)
        $contenu = [System.Net.Http.StringContent]::new($Json,[Text.Encoding]::UTF8,'application/json')
        try {
            if (!$Depart.SignalAndWait(15000)) { throw 'Délai de synchronisation' }
            $reponse = $client.PostAsync($Url,$contenu).GetAwaiter().GetResult()
            [int]$reponse.StatusCode
        } finally {
            $contenu.Dispose()
            $client.Dispose()
        }
    }
    $operations = @([guid]::NewGuid().ToString('N'),[guid]::NewGuid().ToString('N'))
    foreach ($op in $operations) {
        $json = @{creneauId=$id; moniteurId=$c.moniteurId; vehiculeId=$c.vehiculeId
                  dureeMinutes=60; operationId=$op} | ConvertTo-Json -Compress
        $ps = [PowerShell]::Create()
        [void]$ps.AddScript($envoi.ToString()).AddArgument("$api/lecons").AddArgument($session.accessToken).AddArgument($json).AddArgument($barriere)
        $travaux += [pscustomobject]@{Instance=$ps; Tache=$ps.BeginInvoke()}
    }
    $codes = foreach ($t in $travaux) { $t.Instance.EndInvoke($t.Tache) }
    Write-Host "Réponses HTTP : $($codes -join ' et ')"
    if (($codes | Sort-Object) -join ',' -ne '201,409') { throw 'Statuts' }

    $etape = 'preuve SQL finale'
    $preuve = Invoke-EduSql @"
WITH lecons AS (
    SELECT id FROM reservation WHERE eleve_id=$eleve AND creneau_id=$id
      AND operation_id IN ('$($operations[0])','$($operations[1])') AND statut='CONFIRMEE'
), debits AS (
    SELECT minutes FROM mouvement WHERE eleve_id=$eleve AND nature='DEBIT'
      AND lecon_id IN (SELECT id FROM lecons)
)
SELECT (SELECT count(*) FROM lecons), (SELECT count(*) FROM debits),
       (SELECT sum(minutes) FROM debits), solde FROM forfait WHERE eleve_id=$eleve;
"@
    Write-Host 'SQL | réservations | débits | variation (min) | solde (min)'
    Write-Host "SQL | $($preuve.Replace('|',' | '))"
    if ($preuve -ne '1|1|-60|60') { throw 'Écritures' }
    Write-Host 'E06 validé.'
} catch {
    throw "Échec E06 pendant l'étape suivante : $etape. Projet $projet."
} finally {
    foreach ($t in $travaux) { $t.Instance.Dispose() }
    if ($barriere) { $barriere.Dispose() }
    try {
        if ($demarre) {
            $ErrorActionPreference = 'Continue'
            & docker @compose stop api db *> $null
            if ($LASTEXITCODE -ne 0) { Write-Warning "Arrêt à vérifier pour $projet" }
        }
    } finally {
        foreach ($nom in $ancien.Keys) {
            [Environment]::SetEnvironmentVariable($nom,$ancien[$nom],'Process')
        }
    }
}
