import 'evaluation.dart';

abstract interface class DepotLivret {
  Future<List<Evaluation>> livret(int eleveId);
}
