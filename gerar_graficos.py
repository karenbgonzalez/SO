"""
Gera os gráficos de tempo de execução (sequencial x paralelo) em SVG, usando
APENAS a biblioteca padrão do Python (nada para instalar).

Uso:
    python gerar_graficos_svg.py                      # procura resultados/*.csv
    python gerar_graficos_svg.py arquivo1.csv ...     # arquivos específicos
    python gerar_graficos_svg.py --threads 8          # threads da curva paralela

Por padrão, a curva paralela usa threads == número de processadores da máquina.
Os .svg abrem direto no navegador.
"""
import argparse
import csv
import glob
import math
import os
from xml.sax.saxutils import escape

COR_SEQ = "#d62728"
COR_PAR = "#1f77b4"


def fmt_br(n):
    return f"{int(n):,}".replace(",", ".")


def fmt_tempo(v):
    """Rótulo de tick do eixo Y (potências de 10)."""
    if v >= 1:
        return fmt_br(v)
    return f"{v:g}".replace(".", ",")


def gerar_svg(tamanhos, t_seq, t_par, titulo, rotulo_x, x_log, n_threads):
    W, H = 900, 580
    ml, mr, mt, mb = 90, 40, 80, 80
    pw, ph = W - ml - mr, H - mt - mb

    # ---- escalas ----
    ymin_v = min(min(t_seq), min(t_par))
    ymax_v = max(max(t_seq), max(t_par))
    y0 = math.floor(math.log10(ymin_v))
    y1 = math.ceil(math.log10(ymax_v))
    if y1 == y0:
        y1 += 1

    if x_log:
        x0 = math.floor(math.log10(min(tamanhos)))
        x1 = math.ceil(math.log10(max(tamanhos)))
        if x1 == x0:
            x1 += 1
        fx = lambda v: ml + (math.log10(v) - x0) / (x1 - x0) * pw
        xticks = [10 ** e for e in range(x0, x1 + 1)]
    else:
        lo, hi = min(tamanhos), max(tamanhos)
        margem = (hi - lo) * 0.05 or 1
        lo, hi = lo - margem, hi + margem
        fx = lambda v: ml + (v - lo) / (hi - lo) * pw
        xticks = list(tamanhos)

    fy = lambda v: mt + ph - (math.log10(v) - y0) / (y1 - y0) * ph

    s = []
    s.append(f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" '
             f'viewBox="0 0 {W} {H}" font-family="Arial, Helvetica, sans-serif">')
    s.append(f'<rect width="{W}" height="{H}" fill="white"/>')

    # título (pode ter 2 linhas)
    for i, linha in enumerate(titulo.split("\n")):
        s.append(f'<text x="{W/2}" y="{30 + i*22}" text-anchor="middle" '
                 f'font-size="{18 if i == 0 else 13}" font-weight="{"bold" if i == 0 else "normal"}" '
                 f'fill="#222">{escape(linha)}</text>')

    # grade horizontal (log Y) + rótulos
    for e in range(y0, y1 + 1):
        y = fy(10 ** e)
        s.append(f'<line x1="{ml}" y1="{y:.1f}" x2="{ml+pw}" y2="{y:.1f}" stroke="#ddd"/>')
        s.append(f'<text x="{ml-8}" y="{y+4:.1f}" text-anchor="end" font-size="12" '
                 f'fill="#444">{fmt_tempo(10**e)}</text>')
        # sub-grade 2..9 (mais fina)
        if e < y1:
            for k in range(2, 10):
                yy = fy(k * 10 ** e)
                s.append(f'<line x1="{ml}" y1="{yy:.1f}" x2="{ml+pw}" y2="{yy:.1f}" '
                         f'stroke="#f0f0f0"/>')

    # grade vertical + rótulos X
    for v in xticks:
        x = fx(v)
        s.append(f'<line x1="{x:.1f}" y1="{mt}" x2="{x:.1f}" y2="{mt+ph}" stroke="#ddd"/>')
        s.append(f'<text x="{x:.1f}" y="{mt+ph+20}" text-anchor="middle" font-size="12" '
                 f'fill="#444">{fmt_br(v)}</text>')

    # eixos
    s.append(f'<line x1="{ml}" y1="{mt}" x2="{ml}" y2="{mt+ph}" stroke="#222" stroke-width="1.5"/>')
    s.append(f'<line x1="{ml}" y1="{mt+ph}" x2="{ml+pw}" y2="{mt+ph}" stroke="#222" stroke-width="1.5"/>')

    # rótulos dos eixos
    s.append(f'<text x="{ml+pw/2}" y="{H-25}" text-anchor="middle" font-size="14" '
             f'fill="#222">{escape(rotulo_x)}</text>')
    s.append(f'<text transform="translate(24,{mt+ph/2}) rotate(-90)" text-anchor="middle" '
             f'font-size="14" fill="#222">Tempo de execução (ms) — escala log</text>')

    # curvas
    def curva(valores, cor, quadrado):
        pts = " ".join(f"{fx(t):.1f},{fy(v):.1f}" for t, v in zip(tamanhos, valores))
        s.append(f'<polyline points="{pts}" fill="none" stroke="{cor}" stroke-width="2.5"/>')
        for t, v in zip(tamanhos, valores):
            x, y = fx(t), fy(v)
            if quadrado:
                s.append(f'<rect x="{x-4.5:.1f}" y="{y-4.5:.1f}" width="9" height="9" fill="{cor}"/>')
            else:
                s.append(f'<circle cx="{x:.1f}" cy="{y:.1f}" r="5" fill="{cor}"/>')

    curva(t_seq, COR_SEQ, False)
    curva(t_par, COR_PAR, True)

    # legenda
    lx, ly = ml + 15, mt + 15
    s.append(f'<rect x="{lx-8}" y="{ly-14}" width="190" height="52" fill="white" '
             f'stroke="#bbb" rx="4"/>')
    s.append(f'<line x1="{lx}" y1="{ly}" x2="{lx+28}" y2="{ly}" stroke="{COR_SEQ}" stroke-width="2.5"/>')
    s.append(f'<circle cx="{lx+14}" cy="{ly}" r="5" fill="{COR_SEQ}"/>')
    s.append(f'<text x="{lx+38}" y="{ly+4}" font-size="13" fill="#222">Sequencial</text>')
    s.append(f'<line x1="{lx}" y1="{ly+24}" x2="{lx+28}" y2="{ly+24}" stroke="{COR_PAR}" stroke-width="2.5"/>')
    s.append(f'<rect x="{lx+9.5}" y="{ly+19.5}" width="9" height="9" fill="{COR_PAR}"/>')
    s.append(f'<text x="{lx+38}" y="{ly+28}" font-size="13" fill="#222">'
             f'Paralelo ({n_threads} threads)</text>')

    s.append("</svg>")
    return "\n".join(s)


def processa(caminho_csv, threads, pasta_saida):
    with open(caminho_csv, newline="", encoding="utf-8") as f:
        linhas = list(csv.DictReader(f))
    if not linhas:
        print(f"[aviso] {caminho_csv} está vazio, ignorado.")
        return

    nome = os.path.basename(caminho_csv).lower()
    eh_vetor = "produto_escalar" in nome
    prog = "Produto Escalar" if eh_vetor else "Multiplicação de Matrizes"
    rotulo_x = "Tamanho do vetor (n)" if eh_vetor else "Ordem da matriz (n × n)"

    maquina = linhas[0]["maquina"]
    n_proc = int(linhas[0]["processadores"])
    t_esc = threads if threads is not None else n_proc

    seq, par = {}, {}
    for l in linhas:
        tam = int(l["tamanho"])
        seq[tam] = float(l["tempo_seq_ms"])
        if int(l["threads"]) == t_esc:
            par[tam] = float(l["tempo_par_ms"])

    if not par:
        disp = sorted({int(l["threads"]) for l in linhas})
        print(f"[erro] {caminho_csv}: não há dados com {t_esc} threads. Disponíveis: {disp}")
        return

    tams = sorted(par)
    titulo = (f"{prog}: tempo de execução × tamanho\n"
              f"Máquina: {maquina} ({n_proc} processadores)")
    svg = gerar_svg(tams, [seq[t] for t in tams], [par[t] for t in tams],
                    titulo, rotulo_x, eh_vetor, t_esc)

    os.makedirs(pasta_saida, exist_ok=True)
    base = os.path.splitext(os.path.basename(caminho_csv))[0].replace("resultados_", "grafico_")
    saida = os.path.join(pasta_saida, f"{base}_{t_esc}threads.svg")
    with open(saida, "w", encoding="utf-8") as f:
        f.write(svg)
    print(f"Gráfico salvo em: {saida}")


def main():
    ap = argparse.ArgumentParser(description=__doc__,
                                 formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("csvs", nargs="*", help="CSVs dos benchmarks (padrão: resultados/*.csv)")
    ap.add_argument("--threads", type=int, default=None,
                    help="threads da curva paralela (padrão: nº de processadores)")
    ap.add_argument("--saida", default="resultados", help="pasta de saída dos SVGs")
    args = ap.parse_args()

    arquivos = args.csvs or sorted(glob.glob("resultados/resultados_*.csv"))
    if not arquivos:
        print("Nenhum CSV encontrado. Rode antes os benchmarks em Java.")
        return
    for a in arquivos:
        processa(a, args.threads, args.saida)


if __name__ == "__main__":
    main()