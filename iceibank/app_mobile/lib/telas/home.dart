import 'package:flutter/material.dart';

import '../api.dart';
import '../config.dart';
import '../lideranca.dart';
import '../offline/modelos.dart';
import '../offline/offline_first.dart';
import '../sessao.dart';
import '../tema.dart';
import '../widgets/operacao.dart';
import '../widgets/painel_lider.dart';
import '../widgets/painel_pendentes.dart';

class HomeTela extends StatefulWidget {
  const HomeTela({super.key, required this.api, required this.sessao, required this.monitor, required this.offline});

  final Api api;
  final Sessao sessao;
  final MonitorLideranca monitor;
  final OfflineFirst offline;

  @override
  State<HomeTela> createState() => _HomeTelaState();
}

class _HomeTelaState extends State<HomeTela> {
  int _aba = 0;

  static const _titulos = ['Minha agência', 'Transferir', 'Extrato', 'Rede de agências'];

  void _novaConta() {
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (context) => Padding(
        padding: EdgeInsets.fromLTRB(12, 0, 12, MediaQuery.of(context).viewInsets.bottom + 12),
        child: SingleChildScrollView(child: CriarConta(api: widget.api)),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final offline = widget.offline;
    final monitor = widget.monitor;
    Widget aba(List<Widget> filhos) => ListView(padding: const EdgeInsets.fromLTRB(16, 8, 16, 96), children: filhos);

    return Scaffold(
      appBar: AppBar(
        title: Text(_titulos[_aba]),
        actions: [
          ListenableBuilder(
            listenable: offline,
            builder: (context, _) => offline.semRede
                ? Tooltip(
                    message: 'Sem conexão: operações vão para a fila',
                    child: Icon(Icons.cloud_off, color: Theme.of(context).colorScheme.error),
                  )
                : const SizedBox.shrink(),
          ),
          IconButton(tooltip: 'Sair', icon: const Icon(Icons.logout), onPressed: () => widget.sessao.sair()),
        ],
      ),
      body: SafeArea(
        child: IndexedStack(
          index: _aba,
          children: [
            aba([
              _ResumoAgencia(monitor: monitor, offline: offline),
              PainelPendentes(offline: offline),
              ConsultaSaldo(offline: offline),
              DepositoSaque(offline: offline),
            ]),
            aba([Transferencia(api: widget.api)]),
            aba([Historico(api: widget.api)]),
            aba([PainelLider(monitor: monitor)]),
          ],
        ),
      ),
      floatingActionButton: _aba == 0
          ? FloatingActionButton.extended(
              onPressed: _novaConta,
              icon: const Icon(Icons.person_add_alt_1),
              label: const Text('Nova conta'),
            )
          : null,
      bottomNavigationBar: ListenableBuilder(
        listenable: Listenable.merge([offline, monitor]),
        builder: (context, _) {
          final pendentes = offline.fila.length;
          final fora = monitor.foraDoAr.length;
          return NavigationBar(
            selectedIndex: _aba,
            onDestinationSelected: (i) => setState(() => _aba = i),
            destinations: [
              NavigationDestination(
                icon: Badge(
                  isLabelVisible: pendentes > 0,
                  label: Text('$pendentes'),
                  child: const Icon(Icons.account_balance_wallet_outlined),
                ),
                selectedIcon: const Icon(Icons.account_balance_wallet),
                label: 'Conta',
              ),
              const NavigationDestination(
                icon: Icon(Icons.swap_horiz),
                selectedIcon: Icon(Icons.swap_horizontal_circle),
                label: 'Transferir',
              ),
              const NavigationDestination(
                icon: Icon(Icons.receipt_long_outlined),
                selectedIcon: Icon(Icons.receipt_long),
                label: 'Extrato',
              ),
              NavigationDestination(
                icon: Badge(isLabelVisible: fora > 0, label: Text('$fora'), child: const Icon(Icons.hub_outlined)),
                selectedIcon: const Icon(Icons.hub),
                label: 'Rede',
              ),
            ],
          );
        },
      ),
    );
  }
}

class _ResumoAgencia extends StatelessWidget {
  const _ResumoAgencia({required this.monitor, required this.offline});

  final MonitorLideranca monitor;
  final OfflineFirst offline;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: Listenable.merge([monitor, offline]),
      builder: (context, _) {
        final lider = monitor.lider;
        return FaixaMarca(
          titulo: 'ICEIBank',
          subtitulo: 'Saldo, depósito e saque · funciona offline',
          rodape: Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              offline.semRede
                  ? const SeloFaixa(icone: Icons.cloud_off, texto: 'Offline', alerta: true)
                  : const SeloFaixa(icone: Icons.cloud_done, texto: 'Online'),
              SeloFaixa(
                icone: Icons.workspace_premium,
                texto: lider == null ? 'Sem líder' : 'Líder: agência $lider',
                alerta: lider == null,
              ),
              SeloFaixa(
                icone: Icons.dns,
                texto: '${monitor.agenciasNoAr}/$numeroAgencias no ar',
                alerta: monitor.agenciasNoAr < numeroAgencias,
              ),
            ],
          ),
        );
      },
    );
  }
}

class _Cartao extends StatelessWidget {
  const _Cartao({required this.titulo, required this.icone, required this.children, this.ajuda});

  final String titulo;
  final IconData icone;
  final String? ajuda;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    final cores = Theme.of(context).colorScheme;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Container(
                  padding: const EdgeInsets.all(8),
                  decoration: BoxDecoration(
                    color: cores.primary.withValues(alpha: 0.1),
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Icon(icone, size: 20, color: cores.primary),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    titulo,
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700),
                  ),
                ),
              ],
            ),
            if (ajuda != null)
              Padding(
                padding: const EdgeInsets.only(top: 8),
                child: Text(ajuda!, style: Theme.of(context).textTheme.bodySmall),
              ),
            const SizedBox(height: 16),
            ...children,
          ],
        ),
      ),
    );
  }
}

Widget _campo(
  TextEditingController c,
  String rotulo, {
  String? Function(String?)? validator,
  bool decimal = false,
  bool numerico = true,
}) => Padding(
  padding: const EdgeInsets.only(bottom: 12),
  child: TextFormField(
    controller: c,
    keyboardType: numerico ? TextInputType.numberWithOptions(decimal: decimal) : TextInputType.text,
    decoration: InputDecoration(labelText: rotulo),
    validator: validator,
  ),
);

class ConsultaSaldo extends StatefulWidget {
  const ConsultaSaldo({super.key, required this.offline});

  final OfflineFirst offline;

  @override
  State<ConsultaSaldo> createState() => _ConsultaSaldoState();
}

/// Some com o aviso amarelo de "sem conexão / pendente" quando a rede volta e a fila daquela conta
/// foi sincronizada. Conflitos continuam visíveis no painel de pendentes.
mixin _LimpaAvisoOffline<T extends StatefulWidget> on State<T>, OperacaoMixin<T> {
  OfflineFirst get offline;
  int? _contaDoAviso;

  @override
  void initState() {
    super.initState();
    offline.addListener(_verificarAviso);
  }

  @override
  void dispose() {
    offline.removeListener(_verificarAviso);
    super.dispose();
  }

  void _verificarAviso() {
    final conta = _contaDoAviso;
    if (conta == null || resultado?.tipo != TipoMensagem.pendente || offline.semRede) return;
    final aindaNaFila = offline.fila.any((o) => o.conta == conta && o.status == StatusPendente.pendente);
    if (!aindaNaFila) {
      setState(() {
        resultado = null;
        _contaDoAviso = null;
      });
    }
  }
}

class _ConsultaSaldoState extends State<ConsultaSaldo> with OperacaoMixin, _LimpaAvisoOffline {
  final _form = GlobalKey<FormState>();
  final _id = TextEditingController();

  @override
  OfflineFirst get offline => widget.offline;

  void _consultar() {
    if (!_form.currentState!.validate()) return;
    _contaDoAviso = int.parse(_id.text.trim());
    executar(
      () => widget.offline.consultar(int.parse(_id.text.trim())),
      _descrever,
      tipo: (r) => r.offline || r.pendentes > 0 ? TipoMensagem.pendente : TipoMensagem.ok,
    );
  }

  String _descrever(SaldoConsultado r) {
    final c = r.conta;
    final pendentes = r.pendentes == 0
        ? ''
        : ' Saldo provisório, com ${r.pendentes} operaç${r.pendentes == 1 ? 'ão pendente' : 'ões pendentes'}: '
              '${moeda(r.saldoProvisorio)}.';
    if (r.offline) {
      return 'Sem conexão: último saldo conhecido da conta ${c.id} (${c.nomeAluno}), '
          'salvo às ${hora(c.atualizadaEm)}: ${moeda(c.saldo)}.$pendentes';
    }
    return 'Conta ${c.id} (${c.nomeAluno}): saldo ${moeda(c.saldo)}.$pendentes';
  }

  @override
  Widget build(BuildContext context) {
    return Form(
      key: _form,
      child: _Cartao(
        titulo: 'Consultar saldo',
        icone: Icons.search,
        children: [
          _campo(_id, 'Nº da conta', validator: validarConta),
          FilledButton(onPressed: carregando ? null : _consultar, child: const Text('Consultar')),
          Mensagem(resultado),
        ],
      ),
    );
  }
}

class DepositoSaque extends StatefulWidget {
  const DepositoSaque({super.key, required this.offline});

  final OfflineFirst offline;

  @override
  State<DepositoSaque> createState() => _DepositoSaqueState();
}

class _DepositoSaqueState extends State<DepositoSaque> with OperacaoMixin, _LimpaAvisoOffline {
  final _form = GlobalKey<FormState>();
  final _id = TextEditingController();
  final _valor = TextEditingController();

  @override
  OfflineFirst get offline => widget.offline;

  void _operar(bool deposito) {
    if (!_form.currentState!.validate()) return;
    final id = int.parse(_id.text.trim());
    _contaDoAviso = id;
    final valor = lerValor(_valor.text)!;
    final tipo = deposito ? TipoOperacao.deposito : TipoOperacao.saque;
    executar(
      () => widget.offline.operar(id, tipo, valor),
      (r) => r.pendente
          ? 'Sem conexão: ${tipo.nome.toLowerCase()} de ${moeda(valor)} na conta $id guardado na fila. '
                'Saldo provisório: ${moeda(r.saldo)}. Ele será enviado sozinho quando a conexão voltar.'
          : '${tipo.nome} de ${moeda(valor)} realizado. Novo saldo da conta $id: ${moeda(r.saldo)}',
      tipo: (r) => r.pendente ? TipoMensagem.pendente : TipoMensagem.ok,
    );
  }

  @override
  Widget build(BuildContext context) {
    return Form(
      key: _form,
      child: _Cartao(
        titulo: 'Depósito / Saque',
        icone: Icons.payments_outlined,
        children: [
          _campo(_id, 'Nº da conta', validator: validarConta),
          _campo(_valor, 'Valor (R\$)', validator: validarValor, decimal: true),
          Row(
            children: [
              Expanded(
                child: FilledButton(onPressed: carregando ? null : () => _operar(true), child: const Text('Depositar')),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: FilledButton.tonal(
                  onPressed: carregando ? null : () => _operar(false),
                  child: const Text('Sacar'),
                ),
              ),
            ],
          ),
          Mensagem(resultado),
        ],
      ),
    );
  }
}

class Transferencia extends StatefulWidget {
  const Transferencia({super.key, required this.api});

  final Api api;

  @override
  State<Transferencia> createState() => _TransferenciaState();
}

class _TransferenciaState extends State<Transferencia> with OperacaoMixin {
  final _form = GlobalKey<FormState>();
  final _origem = TextEditingController();
  final _destino = TextEditingController();
  final _valor = TextEditingController();

  Future<void> _transferir() async {
    if (!_form.currentState!.validate()) return;
    final origem = int.parse(_origem.text.trim());
    final destino = int.parse(_destino.text.trim());
    final valor = lerValor(_valor.text)!;
    setState(() {
      carregando = true;
      resultado = null;
    });
    Resultado r;
    try {
      final resp = await widget.api.transferir(origem, destino, valor);
      final pendentes = (resp['pendentesDeConfirmacao'] as List?) ?? const [];
      r = Resultado(
        TipoMensagem.ok,
        'Transferência de ${moeda(valor)} da conta $origem para a conta $destino concluída pelo 2PC '
        '(coordenada pela agência ${resp['coordenador']}).'
        '${pendentes.isEmpty ? '' : ' A agência ${pendentes.join(', ')} recebe a confirmação assim que responder.'}',
      );
    } on ErroApi catch (e) {
      r = _descreverFalha(e);
    }
    if (mounted) {
      setState(() {
        resultado = r;
        carregando = false;
      });
    }
  }

  Resultado _descreverFalha(ErroApi e) {
    if (e.status == 422) {
      final motivos = ((e.dados?['motivos'] as List?) ?? const []).join(' ');
      return Resultado(
        TipoMensagem.erro,
        'Transferência abortada pelo 2PC: ${motivos.isEmpty ? e.mensagem : motivos} Nenhum valor foi movimentado.',
      );
    }
    if (e.dados?['resultado'] == 'INDETERMINADO') {
      return Resultado(TipoMensagem.pendente, e.mensagem);
    }
    if (e.semConexao) {
      return const Resultado(
        TipoMensagem.pendente,
        'A agência não respondeu a tempo. O 2PC pode ter concluído ou abortado a transferência: '
        'confira o saldo e o extrato antes de tentar de novo.',
      );
    }
    return Resultado(TipoMensagem.erro, e.toString());
  }

  @override
  Widget build(BuildContext context) {
    return Form(
      key: _form,
      child: _Cartao(
        titulo: 'Transferência',
        icone: Icons.swap_horiz,
        ajuda: 'Toda transferência passa pelo 2PC, coordenado pela agência líder: ou as duas contas mudam, ou nenhuma.',
        children: [
          _campo(_origem, 'Conta de origem', validator: validarConta),
          _campo(_destino, 'Conta de destino', validator: validarConta),
          _campo(_valor, 'Valor (R\$)', validator: validarValor, decimal: true),
          FilledButton(
            onPressed: carregando ? null : _transferir,
            child: Text(carregando ? 'Transferindo...' : 'Transferir'),
          ),
          if (carregando) ...[
            const SizedBox(height: 12),
            const LinearProgressIndicator(),
            const SizedBox(height: 8),
            Text(
              'Executando o 2PC: as agências votam e a líder decide. Pode levar alguns segundos.',
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ],
          Mensagem(resultado),
        ],
      ),
    );
  }
}

class CriarConta extends StatefulWidget {
  const CriarConta({super.key, required this.api});

  final Api api;

  @override
  State<CriarConta> createState() => _CriarContaState();
}

class _CriarContaState extends State<CriarConta> with OperacaoMixin {
  final _form = GlobalKey<FormState>();
  final _id = TextEditingController();
  final _nome = TextEditingController();
  final _saldo = TextEditingController(text: '0');

  void _criar() {
    if (!_form.currentState!.validate()) return;
    executar(
      () => widget.api.criarConta(int.parse(_id.text.trim()), _nome.text.trim(), lerValor(_saldo.text)!),
      (c) =>
          'Conta ${c['id']} criada para ${c['nomeAluno']} na agência '
          '${agenciaResponsavel(c['id'] as int)}, saldo ${moeda(c['saldo'] as num)}.',
    );
  }

  @override
  Widget build(BuildContext context) {
    return Form(
      key: _form,
      child: _Cartao(
        titulo: 'Criar conta',
        icone: Icons.person_add_alt_1,
        ajuda: 'A conta vai para a agência nº % $numeroAgencias (ex.: conta 4 → agência 1).',
        children: [
          _campo(_id, 'Nº da conta', validator: validarConta),
          _campo(
            _nome,
            'Nome do aluno',
            numerico: false,
            validator: (v) => (v == null || v.trim().isEmpty) ? 'Informe o nome' : null,
          ),
          _campo(
            _saldo,
            'Saldo inicial (R\$)',
            decimal: true,
            validator: (v) {
              final s = lerValor(v ?? '');
              return s == null || s < 0 ? 'Informe um saldo válido' : null;
            },
          ),
          FilledButton(onPressed: carregando ? null : _criar, child: const Text('Criar')),
          Mensagem(resultado),
        ],
      ),
    );
  }
}

typedef _TipoEvento = ({
  String Function(Map<String, dynamic> d) descricao,
  int Function(Map<String, dynamic> d) sinal,
  String campoValor,
});

_TipoEvento _evento(String Function(Map<String, dynamic> d) descricao, int sinal, {String campoValor = 'valor'}) =>
    (descricao: descricao, sinal: (_) => sinal, campoValor: campoValor);

int _sinal2pc(Map<String, dynamic> d) => d['tipo'] == 'DEBITO' ? -1 : 1;

final Map<String, _TipoEvento> _tiposEvento = {
  'CRIAR_CONTA': _evento((_) => 'Abertura de conta', 1, campoValor: 'saldoInicial'),
  'DEPOSITO': _evento((_) => 'Depósito', 1),
  'SAQUE': _evento((_) => 'Saque', -1),
  'RENDIMENTO_CDB': _evento((d) => 'Rendimento CDB (${((d['taxa'] as num) * 100).toStringAsFixed(2)}%)', 1),
  'TRANSFERENCIA_DEBITO': _evento((d) => 'Transferência enviada para conta ${d['idDestino']}', -1),
  'TRANSFERENCIA_CREDITO': _evento((d) => 'Transferência recebida da conta ${d['idOrigem']}', 1),
  'TRANSFERENCIA_CREDITO_REMOTO': _evento((d) => 'Transferência recebida da agência ${d['origemAgencia']}', 1),
  'TRANSFERENCIA_FALHOU': _evento((d) => 'Falha ao transferir para conta ${d['idDestino']} (valor devolvido)', 1),
  'TRANSFERENCIA_CONFIRMADA': _evento((d) => 'Transferência para conta ${d['idDestino']} confirmada pelo destino', 0),
  'TRANSFERENCIA_ESTORNADA': _evento((d) => 'Estorno: ${d['motivo']}', 1),
  '2PC_VOTO_SIM': _evento(
    (d) => d['tipo'] == 'DEBITO' ? 'Transferência: valor reservado (2PC)' : 'Transferência a receber (2PC)',
    0,
  ),
  '2PC_VOTO_NAO': _evento((d) => 'Transferência recusada: ${d['motivo']}', 0),
  '2PC_COMMIT_APLICADO': (
    descricao: (d) => d['tipo'] == 'DEBITO' ? 'Transferência enviada (2PC)' : 'Transferência recebida (2PC)',
    sinal: _sinal2pc,
    campoValor: 'valor',
  ),
  '2PC_ABORT_APLICADO': _evento((_) => 'Transferência abortada pelo 2PC (nada movimentado)', 0),
};

class Historico extends StatefulWidget {
  const Historico({super.key, required this.api});

  final Api api;

  @override
  State<Historico> createState() => _HistoricoState();
}

class _HistoricoState extends State<Historico> with OperacaoMixin {
  final _form = GlobalKey<FormState>();
  final _id = TextEditingController();
  List<Map<String, dynamic>>? _eventos;

  Future<void> _buscar() async {
    if (!_form.currentState!.validate()) return;
    setState(() => _eventos = null);
    final r = await executar(() => widget.api.historico(int.parse(_id.text.trim())), (r) {
      final c = r['conta'] as Map<String, dynamic>;
      return 'Conta ${c['id']} (${c['nomeAluno']}) — saldo atual: ${moeda(c['saldo'] as num)}';
    });
    if (r != null && mounted) {
      setState(() => _eventos = (r['eventos'] as List).cast<Map<String, dynamic>>());
    }
  }

  @override
  Widget build(BuildContext context) {
    final eventos = _eventos;
    return Form(
      key: _form,
      child: _Cartao(
        titulo: 'Histórico da conta',
        icone: Icons.receipt_long,
        ajuda: 'Últimos 20 eventos, mais recente primeiro, com o relógio vetorial de cada um. Precisa de conexão.',
        children: [
          _campo(_id, 'Nº da conta', validator: validarConta),
          FilledButton(onPressed: carregando ? null : _buscar, child: const Text('Ver histórico')),
          Mensagem(resultado),
          if (eventos != null && eventos.isEmpty)
            const Padding(padding: EdgeInsets.only(top: 12), child: Text('Nenhum evento registrado para esta conta.')),
          if (eventos != null && eventos.isNotEmpty) ...[
            const SizedBox(height: 8),
            for (final ev in eventos) _LinhaEvento(ev),
          ],
        ],
      ),
    );
  }
}

class _LinhaEvento extends StatelessWidget {
  const _LinhaEvento(this.evento);

  final Map<String, dynamic> evento;

  @override
  Widget build(BuildContext context) {
    final textos = Theme.of(context).textTheme;
    final detalhes = (evento['detalhes'] as Map).cast<String, dynamic>();
    final tipo = _tiposEvento[evento['tipo']] ?? _evento((_) => '${evento['tipo']}', 0);
    final valor = detalhes[tipo.campoValor] as num?;
    final vetor = (evento['timestampVetorial'] as List).join(', ');
    final quando = DateTime.tryParse('${evento['horaParede']}')?.toLocal();
    final (String prefixo, Color? cor) = switch (tipo.sinal(detalhes)) {
      > 0 => ('+ ', Colors.green.shade800),
      < 0 => ('- ', Theme.of(context).colorScheme.error),
      _ => ('', null),
    };

    return Container(
      padding: const EdgeInsets.symmetric(vertical: 8),
      decoration: BoxDecoration(
        border: Border(bottom: BorderSide(color: Theme.of(context).dividerColor)),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(tipo.descricao(detalhes), style: textos.bodyMedium),
                Text('${quando != null ? hora(quando) : '--:--:--'}  ·  [$vetor]', style: textos.bodySmall),
              ],
            ),
          ),
          if (valor != null)
            Text(
              '$prefixo${moeda(valor)}',
              style: textos.bodyMedium?.copyWith(color: cor, fontWeight: FontWeight.w600),
            ),
        ],
      ),
    );
  }
}
