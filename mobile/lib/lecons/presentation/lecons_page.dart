import 'package:material_ui/material_ui.dart';
import 'package:intl/intl.dart';

import '../domain/lecon.dart';

class LeconsPage extends StatefulWidget {
  const LeconsPage({super.key, required this.charger});

  final Future<List<Lecon>> Function() charger;

  @override
  State<LeconsPage> createState() => _LeconsPageState();
}

class _LeconsPageState extends State<LeconsPage> {
  late Future<List<Lecon>> lecons = widget.charger();
  final format = DateFormat('dd/MM/yyyy • HH:mm');

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('EduDrive · Leçons')),
      body: FutureBuilder<List<Lecon>>(
        future: lecons,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done) {
            return const Center(child: CircularProgressIndicator());
          }
          if (snapshot.hasError) {
            return Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Text('Impossible de charger les leçons.'),
                  TextButton(
                    onPressed: () => setState(() => lecons = widget.charger()),
                    child: const Text('Réessayer'),
                  ),
                ],
              ),
            );
          }
          final liste = snapshot.requireData;
          if (liste.isEmpty) {
            return const Center(child: Text('Aucune leçon prévue.'));
          }
          return ListView.builder(
            itemCount: liste.length,
            itemBuilder: (context, index) {
              final lecon = liste[index];
              return ListTile(
                leading: const Icon(Icons.directions_car_outlined),
                title: Text(lecon.type),
                subtitle: Text(format.format(lecon.debut)),
                trailing: Text('${lecon.dureeMinutes} min'),
              );
            },
          );
        },
      ),
    );
  }
}
