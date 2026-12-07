import 'package:flutter/material.dart';

const corMarca = Color(0xFF0D47A1);
const corMarcaEscura = Color(0xFF062A63);

ThemeData temaIceibank() {
  final cores = ColorScheme.fromSeed(
    seedColor: corMarca,
    dynamicSchemeVariant: DynamicSchemeVariant.fidelity,
    surface: const Color(0xFFF6F8FC),
  );
  final cantos = BorderRadius.circular(14);
  return ThemeData(
    useMaterial3: true,
    colorScheme: cores,
    scaffoldBackgroundColor: cores.surface,
    appBarTheme: AppBarTheme(
      backgroundColor: cores.surface,
      surfaceTintColor: Colors.transparent,
      titleTextStyle: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: cores.onSurface),
    ),
    cardTheme: CardThemeData(
      elevation: 0,
      color: Colors.white,
      margin: const EdgeInsets.only(bottom: 12),
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: BorderSide(color: cores.outlineVariant.withValues(alpha: 0.6)),
      ),
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: cores.surfaceContainerLow,
      isDense: true,
      border: OutlineInputBorder(borderRadius: cantos, borderSide: BorderSide.none),
      enabledBorder: OutlineInputBorder(borderRadius: cantos, borderSide: BorderSide.none),
      focusedBorder: OutlineInputBorder(
        borderRadius: cantos,
        borderSide: BorderSide(color: cores.primary, width: 2),
      ),
      errorBorder: OutlineInputBorder(
        borderRadius: cantos,
        borderSide: BorderSide(color: cores.error),
      ),
    ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(
        minimumSize: const Size.fromHeight(50),
        shape: RoundedRectangleBorder(borderRadius: cantos),
        textStyle: const TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
      ),
    ),
    navigationBarTheme: NavigationBarThemeData(
      backgroundColor: Colors.white,
      indicatorColor: cores.primary.withValues(alpha: 0.12),
      labelTextStyle: WidgetStateProperty.all(const TextStyle(fontSize: 12, fontWeight: FontWeight.w600)),
    ),
  );
}

class FaixaMarca extends StatelessWidget {
  const FaixaMarca({super.key, required this.titulo, required this.subtitulo, this.rodape});

  final String titulo;
  final String subtitulo;
  final Widget? rodape;

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.only(bottom: 16),
      padding: const EdgeInsets.fromLTRB(20, 20, 20, 20),
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(22),
        gradient: const LinearGradient(
          colors: [corMarca, corMarcaEscura],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(
                  color: Colors.white.withValues(alpha: 0.15),
                  borderRadius: BorderRadius.circular(14),
                ),
                child: const Icon(Icons.account_balance, color: Colors.white, size: 28),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      titulo,
                      style: const TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.w700),
                    ),
                    Text(subtitulo, style: TextStyle(color: Colors.white.withValues(alpha: 0.8))),
                  ],
                ),
              ),
            ],
          ),
          if (rodape != null) ...[const SizedBox(height: 16), rodape!],
        ],
      ),
    );
  }
}

class SeloFaixa extends StatelessWidget {
  const SeloFaixa({super.key, required this.icone, required this.texto, this.alerta = false});

  final IconData icone;
  final String texto;
  final bool alerta;

  @override
  Widget build(BuildContext context) {
    final cor = alerta ? Colors.amber.shade300 : Colors.white;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: alerta ? 0.2 : 0.12),
        borderRadius: BorderRadius.circular(30),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icone, size: 16, color: cor),
          const SizedBox(width: 6),
          Text(
            texto,
            style: TextStyle(color: cor, fontWeight: FontWeight.w600, fontSize: 13),
          ),
        ],
      ),
    );
  }
}
