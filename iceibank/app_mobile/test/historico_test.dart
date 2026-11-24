import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:iceibank_app/api.dart';
import 'package:iceibank_app/config.dart';
import 'package:iceibank_app/sessao.dart';
import 'package:iceibank_app/telas/home.dart';
import 'package:shared_preferences/shared_preferences.dart';

const _resposta = '''
{"conta":{"id":4,"nomeAluno":"Ana","saldo":160.5},
 "eventos":[
  {"agencia":"agencia-1","tipo":"SAQUE","timestampVetorial":[0,3,0],"horaParede":"2026-11-16T12:00:02Z","detalhes":{"idConta":4,"valor":40}},
  {"agencia":"agencia-1","tipo":"DEPOSITO","timestampVetorial":[0,2,0],"horaParede":"2026-11-16T12:00:01Z","detalhes":{"idConta":4,"valor":100.5}},
  {"agencia":"agencia-1","tipo":"CRIAR_CONTA","timestampVetorial":[0,1,0],"horaParede":"2026-11-16T12:00:00Z","detalhes":{"idConta":4,"saldoInicial":100}}
 ]}
''';

void main() {
  testWidgets('histórico busca na agência dona da conta e lista os eventos', (tester) async {
    SharedPreferences.setMockInitialValues({});
    final sessao = await Sessao.carregar();
    Uri? pedida;
    final api = Api(
      sessao,
      cliente: MockClient((req) async {
        pedida = req.url;
        return http.Response.bytes(_resposta.codeUnits, 200, headers: {'content-type': 'application/json'});
      }),
    );

    await tester.pumpWidget(MaterialApp(home: Scaffold(body: SingleChildScrollView(child: Historico(api: api)))));
    await tester.enterText(find.byType(TextFormField), '4');
    await tester.tap(find.text('Ver histórico'));
    await tester.pumpAndSettle();

    expect(pedida!.port, portaBase + 1);
    expect(pedida!.path, '/contas/4/historico');
    expect(find.textContaining('Conta 4 (Ana)'), findsOneWidget);
    expect(find.text('Saque'), findsOneWidget);
    expect(find.text(r'- R$ 40,00'), findsOneWidget);
    expect(find.text(r'+ R$ 100,50'), findsOneWidget);
    expect(find.text('Abertura de conta'), findsOneWidget);
    expect(find.textContaining('[0, 1, 0]'), findsOneWidget);
  });
}
