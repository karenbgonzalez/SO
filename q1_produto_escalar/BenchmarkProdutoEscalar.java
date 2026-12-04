import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.TreeSet;

/*
 * Roda o produto escalar sequencial e o paralelo sobre os MESMOS vetores, para vários tamanhos e várias quantidades de threads
 * Calcula o Speedup: Sp = Ts / Tp.
 *
 * Uso:  java BenchmarkProdutoEscalar [nome-da-maquina]
 * Saída: tabela na tela + resultados/resultados_produto_escalar_<nome>.csv e .txt
 */

public class BenchmarkProdutoEscalar {

    static final int[] TAMANHOS = {1_000, 10_000, 100_000, 1_000_000, 10_000_000, 50_000_000, 100_000_000};
    static final int[] THREADS = {1, 2, 4, 8, 16, 32};
    static final int AQUECIMENTO = 5;

    public static void main(String[] args) throws IOException {
        int numProcessadores = Runtime.getRuntime().availableProcessors();
        String maquina = args.length > 0 ? args[0] : numProcessadores + "cpus";

        // Quantidades de threads testadas: a lista fixa + o número de processadores da máquina
        TreeSet<Integer> listaThreads = new TreeSet<>();
        for (int t : THREADS) listaThreads.add(t);
        listaThreads.add(numProcessadores);

        new File("resultados").mkdirs();
        PrintWriter csv = new PrintWriter(new File("resultados/resultados_produto_escalar_" + maquina + ".csv"), StandardCharsets.UTF_8);
        PrintWriter txt = new PrintWriter(new File("resultados/resultados_produto_escalar_" + maquina + ".txt"), StandardCharsets.UTF_8);
        csv.println("maquina,processadores,tamanho,threads,repeticoes,tempo_seq_ms,tempo_par_ms,speedup");

        imprime(txt, "==============================================================================");
        imprime(txt, " PRODUTO ESCALAR - SEQUENCIAL x PARALELO");
        imprime(txt, " Máquina: " + maquina + "   |   Processadores disponíveis: " + numProcessadores);
        imprime(txt, " Java " + System.getProperty("java.version") + "   |   " + System.getProperty("os.name"));
        imprime(txt, "------------------------------------------------------------------------------");
        imprime(txt, "Observação: Cada tempo é a média de várias repetições, pois o tempo de uma execução varia");
        imprime(txt, "==============================================================================");

        aquecimentoGeral(listaThreads);

        Random rand = new Random(1000000);

        for (int tamanho : TAMANHOS) {
            long[] vetorA;
            long[] vetorB;
            try {
                vetorA = new long[tamanho];
                vetorB = new long[tamanho];
            } catch (OutOfMemoryError e) {
                imprime(txt, String.format("%nTamanho %,d ignorado: memória insuficiente (tente java -Xmx4g ...)", tamanho));
                continue;
            }
            for (int i = 0; i < tamanho; i++) {
                vetorA[i] = rand.nextInt(10000);
                vetorB[i] = rand.nextInt(10000);
            }

            // Mais repetições em vetores pequenos pra média ser estável
            int repeticoes = (int) Math.max(10, Math.min(200, 10_000_000L / tamanho));
            Integer[] confThreads = listaThreads.toArray(new Integer[0]);

            // Aquecimento de todas as versões com este tamanho de vetor
            for (int i = 0; i < AQUECIMENTO; i++) {
                ProdutoEscalarSequencial.calculaProdutoEscalar(vetorA, vetorB, tamanho);
                for (int numThreads : confThreads) {
                    ProdutoEscalarParalelo.calculaProdutoEscalarParalelo(vetorA, vetorB, tamanho, numThreads);
                }
            }
            System.gc();

            long resultadoSeq = 0;
            long totalSeq = 0;
            long[] resultadoPar = new long[confThreads.length];
            long[] totalPar = new long[confThreads.length];
            for (int r = 0; r < repeticoes; r++) {
                long t0 = System.nanoTime();
                resultadoSeq = ProdutoEscalarSequencial.calculaProdutoEscalar(vetorA, vetorB, tamanho);
                totalSeq += System.nanoTime() - t0;

                for (int j = 0; j < confThreads.length; j++) {
                    t0 = System.nanoTime();
                    resultadoPar[j] = ProdutoEscalarParalelo.calculaProdutoEscalarParalelo(vetorA, vetorB, tamanho, confThreads[j]);
                    totalPar[j] += System.nanoTime() - t0;
                }
            }
            double tempoSeq = totalSeq / (double) repeticoes / 1_000_000.0;

            imprime(txt, "");
            imprime(txt, String.format("Tamanho do vetor: %,d   (%d repetições)", tamanho, repeticoes));
            imprime(txt, "-------------------------------------------------------------");
            imprime(txt, String.format("%-24s | %14s | %15s", "Versão", "Tempo (ms)", "Speedup (Ts/Tp)"));
            imprime(txt, "-------------------------------------------------------------");
            imprime(txt, String.format("%-24s | %14.4f | %14s", "Sequencial", tempoSeq, "1,00x"));

            for (int j = 0; j < confThreads.length; j++) {
                int numThreads = confThreads[j];
                double tempoPar = totalPar[j] / (double) repeticoes / 1_000_000.0;
                double speedup = tempoSeq / tempoPar;
                String nome = "Paralelo - " + numThreads + (numThreads == 1 ? " thread" : " threads");
                if (numThreads == numProcessadores) nome += "*";

                imprime(txt, String.format("%-24s | %14.4f | %13.2fx", nome, tempoPar, speedup));
                // Só avisa se o resultado do paralelo for diferente do sequencial
                if (resultadoPar[j] != resultadoSeq) {
                    imprime(txt, "   ERRO: resultado diferente do sequencial (" + resultadoPar[j] + " != " + resultadoSeq + ")");
                }
                csv.printf(java.util.Locale.ROOT, "%s,%d,%d,%d,%d,%.6f,%.6f,%.6f%n",
                        maquina, numProcessadores, tamanho, numThreads, repeticoes, tempoSeq, tempoPar, speedup);
            }
            csv.flush();
            txt.flush();
        }
        imprime(txt, "");
        imprime(txt, "* = quantidade de threads igual ao número de processadores da máquina");
        imprime(txt, "Arquivos gerados: resultados/resultados_produto_escalar_" + maquina + ".csv e .txt");
        csv.close();
        txt.close();
    }

    // Executa todas as versões várias vezes antes de medir qualquer coisa para que o JIT da JVM já tenha compilado os laços das duas versões
    static void aquecimentoGeral(TreeSet<Integer> listaThreads) {
        int n = 1_000_000;
        long[] a = new long[n];
        long[] b = new long[n];
        for (int i = 0; i < n; i++) { a[i] = i % 100; b[i] = i % 7; }
        for (int i = 0; i < 50; i++) {
            ProdutoEscalarSequencial.calculaProdutoEscalar(a, b, n);
            for (int t : listaThreads) {
                ProdutoEscalarParalelo.calculaProdutoEscalarParalelo(a, b, n, t);
            }
        }
    }

    static void imprime(PrintWriter txt, String linha) {
        System.out.println(linha);
        txt.println(linha);
    }
}
