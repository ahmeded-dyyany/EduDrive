import 'package:material_ui/material_ui.dart';

import 'lecons/data/lecon_api.dart';
import 'lecons/presentation/lecons_page.dart';

void main() {
  runApp(
    const MaterialApp(
      title: 'EduDrive',
      debugShowCheckedModeBanner: false,
      home: LeconsPage(charger: chargerLecons),
    ),
  );
}
