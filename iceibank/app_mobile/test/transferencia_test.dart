import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:iceibank_app/api.dart';
import 'package:iceibank_app/sessao.dart';
import 'package:iceibank_app/telas/home.dart';
import 'package:shared_preferences/shared_preferences.dart';

Future<void> _transferir(WidgetTester tester, http.Response resposta) async {
  SharedPreferences.setMockInitialValues({});
  final sessao = await Sessao.carregar();
  final api = Api(sessao, cliente: MockClient((req) async => resposta));
  await tester.pumpWidget(MaterialApp(home: Scaffold(body: SingleChildScrollView(child: Transferencia(api: api)))));
  await tester.enterText(find.byType(TextFormField).at(0), '3');
  await tester.enterText(find.byType(TextFormField).at(1), '4');
  await tester.enterText(find.byType(TextFormField).at(2), '50');
  await tester.tap(find.text('Transferir'));
  await tester.pumpAndSettle();
}

http.Response _json(int status, Map<String, dynamic> corpo) =>
    http.Response.bytes(utf8.encode(jsonEncode(corpo)), status, headers: {'content-type': 'application/json'});

void main() {
  testWidgets('COMMIT mostra a transferência concluída e quem coordenou', (tester) async {
    await _transferir(
      tester,
      _json(200, {'txId': 't1', 'resultado': 'COMMIT', 'coordenador': 2, 'motivos': [], 'pendentesDeConfirmacao': []}),
    );
    expect(find.textContaining('concluída pelo 2PC (coordenada pela agência 2)'), findsOneWidget);
  });

  testWidgets('422 mostra o ABORT com os motivos e que nada foi movimentado', (tester) async {
    await _transferir(
      tester,
      _json(422, {
        'txId': 't2',
        'resultado': 'ABORT',
        'motivos': ['Saldo insuficiente.'],
        'erro': 'Transferência abortada: Saldo insuficiente.',
      }),
    );
    expect(find.textContaining('abortada pelo 2PC: Saldo insuficiente. Nenhum valor foi movimentado.'), findsOneWidget);
  });
}
