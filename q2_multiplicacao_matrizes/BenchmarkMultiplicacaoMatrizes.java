import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.TreeSet;

/*
 * Roda a multiplicação de matrizes sequencial e a paralela sobre as MESMAS matrizes, para várias ordens e várias quantidades de threads
 * Calcula o Speedup: Sp = Ts / Tp.
 *
 * Uso:  java Benchmark [nome-da-maquina]
 * Saída: tabela na tela + resultados/resultados_multiplicacao_matrizes_<nome>.csv e .txt
 */

public class BenchmarkMultiplicacaoMatrizes {

    static final int[] TAMANHOS = {200, 400, 800, 1200};
    static final int[] THREADS = {1, 2, 4, 8, 16};
    static final int AQUECIMENTO = 5;
    static final int REPETICOES = 10;

    public static void main(String[] args) throws IOException, InterruptedException {
        int numProcessadores = Runtime.getRuntime().availableProcessors();
        String maquina = args.length > 0 ? args[0] : numProcessadores + "cpus";

        // Quantidades de threads testadas: a lista fixa + o número de processadores da máquina
        TreeSet<Integer> listaThreads = new TreeSet<>();
        for (int t : THREADS) listaThreads.add(t);
        listaThreads.add(numProcessadores);

        new File("resultados").mkdirs();
        String base = "resultados/resultados_multiplicacao_matrizes_" + maquina;
        PrintWriter csv = new PrintWriter(new File(base + ".csv"), StandardCharsets.UTF_8);
        PrintWriter txt = new PrintWriter(new File(base + ".txt"), StandardCharsets.UTF_8);
        csv.println("maquina,processadores,tamanho,threads,repeticoes,tempo_seq_ms,tempo_par_ms,speedup");

        imprime(txt, "==============================================================================");
        imprime(txt, " MULTIPLICAÇÃO DE MATRIZES - SEQUENCIAL x PARALELO");
        imprime(txt, " Máquina: " + maquina + "   |   Processadores disponíveis: " + numProcessadores);
        imprime(txt, " Java " + System.getProperty("java.version") + "   |   " + System.getProperty("os.name"));
        imprime(txt, "------------------------------------------------------------------------------");
        imprime(txt, "Observação: Cada tempo é a média de várias repetições, pois o tempo de uma execução varia");
        imprime(txt, "==============================================================================");

        aquecimentoGeral(listaThreads);

        for (int tamanho : TAMANHOS) {
            double[][] a = MultiplicacaoMatrizesSequencial.gerar(tamanho, 1);
            double[][] b = MultiplicacaoMatrizesSequencial.gerar(tamanho, 2);
            Integer[] confThreads = listaThreads.toArray(new Integer[0]);

            // Aquecimento de todas as versões com este tamanho de matriz
            for (int i = 0; i < AQUECIMENTO; i++) {
                MultiplicacaoMatrizesSequencial.multiplicar(a, b);
                for (int numThreads : confThreads) {
                    MultiplicacaoMatrizesParalela.multiplicar(a, b, numThreads);
                }
            }
            System.gc();

            long totalSeq = 0;
            long[] totalPar = new long[confThreads.length];
            boolean[] resultadosCorretos = new boolean[confThreads.length];
            Arrays.fill(resultadosCorretos, true);
            for (int r = 0; r < REPETICOES; r++) {
                long t0 = System.nanoTime();
                double[][] resultadoSeq = MultiplicacaoMatrizesSequencial.multiplicar(a, b);
                totalSeq += System.nanoTime() - t0;

                for (int j = 0; j < confThreads.length; j++) {
                    t0 = System.nanoTime();
                    double[][] resultadoPar = MultiplicacaoMatrizesParalela.multiplicar(a, b, confThreads[j]);
                    totalPar[j] += System.nanoTime() - t0;
                    if (!Arrays.deepEquals(resultadoPar, resultadoSeq)) {
                        resultadosCorretos[j] = false;
                    }
                }
            }
            double tempoSeq = totalSeq / (double) REPETICOES / 1_000_000.0;

            imprime(txt, "");
            imprime(txt, String.format("Tamanho da matriz: %,d x %,d   (%d repetições)", tamanho, tamanho, REPETICOES));
            imprime(txt, "-------------------------------------------------------------");
            imprime(txt, String.format("%-24s | %14s | %15s", "Versão", "Tempo (ms)", "Speedup (Ts/Tp)"));
            imprime(txt, "-------------------------------------------------------------");
            imprime(txt, String.format("%-24s | %14.4f | %14s", "Sequencial", tempoSeq, "1,00x"));

            for (int j = 0; j < confThreads.length; j++) {
                int numThreads = confThreads[j];
                double tempoPar = totalPar[j] / (double) REPETICOES / 1_000_000.0;
                double speedup = tempoSeq / tempoPar;
                String nome = "Paralelo - " + numThreads + (numThreads == 1 ? " thread" : " threads");
                if (numThreads == numProcessadores) nome += "*";

                imprime(txt, String.format("%-24s | %14.4f | %13.2fx", nome, tempoPar, speedup));
                // Só avisa se o resultado do paralelo for diferente do sequencial
                if (!resultadosCorretos[j]) {
                    imprime(txt, "   ERRO: resultado diferente do sequencial");
                }
                csv.printf(java.util.Locale.ROOT, "%s,%d,%d,%d,%d,%.6f,%.6f,%.6f%n",
                        maquina, numProcessadores, tamanho, numThreads, REPETICOES, tempoSeq, tempoPar, speedup);
            }
            csv.flush();
            txt.flush();
        }
        imprime(txt, "");
        imprime(txt, "* = quantidade de threads igual ao número de processadores da máquina");
        imprime(txt, "Arquivos gerados: " + base + ".csv e .txt");
        csv.close();
        txt.close();
    }

    // Executa todas as versões várias vezes antes de medir qualquer coisa para que o JIT da JVM já tenha compilado os laços das duas versões
    static void aquecimentoGeral(TreeSet<Integer> listaThreads) throws InterruptedException {
        double[][] a = MultiplicacaoMatrizesSequencial.gerar(200, 3);
        double[][] b = MultiplicacaoMatrizesSequencial.gerar(200, 4);
        for (int i = 0; i < 20; i++) {
            MultiplicacaoMatrizesSequencial.multiplicar(a, b);
            for (int t : listaThreads) {
                MultiplicacaoMatrizesParalela.multiplicar(a, b, t);
            }
        }
    }

    static void imprime(PrintWriter txt, String linha) {
        System.out.println(linha);
        txt.println(linha);
    }
}
