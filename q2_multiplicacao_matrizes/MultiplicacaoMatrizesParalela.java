import java.util.Random;
import java.util.Scanner;

public class MultiplicacaoMatrizesParalela {

    static final int AQUECIMENTO = 10;
    static final int REPETICOES = 10;

    static class Trabalhador extends Thread {
        private final double[][] a, b, c;
        private final int ini, fim;

        Trabalhador(double[][] a, double[][] b, double[][] c, int ini, int fim) {
            this.a = a; this.b = b; this.c = c;
            this.ini = ini; this.fim = fim;
        }

        @Override
        public void run() {
            int n = b.length;
            for (int i = ini; i < fim; i++)
                for (int k = 0; k < n; k++) {
                    double aik = a[i][k];
                    for (int j = 0; j < n; j++)
                        c[i][j] += aik * b[k][j];
                }
        }
    }

    static double[][] gerar(int n, long semente) {
        Random r = new Random(semente);
        double[][] m = new double[n][n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++)
                m[i][j] = r.nextDouble();
        return m;
    }

    static double[][] multiplicar(double[][] a, double[][] b, int t) throws InterruptedException {
        int n = a.length;
        double[][] c = new double[n][n];
        Trabalhador[] ts = new Trabalhador[t];
        int base = n / t, resto = n % t, ini = 0;
        for (int i = 0; i < t; i++) {
            int fim = ini + base + (i < resto ? 1 : 0);
            ts[i] = new Trabalhador(a, b, c, ini, fim);
            ts[i].start();
            ini = fim;
        }
        for (Trabalhador th : ts) th.join();
        return c;
    }

    public static void main(String[] args) throws InterruptedException {
        int numMaxThreads = Runtime.getRuntime().availableProcessors();
        System.out.println("Processadores disponíveis: " + numMaxThreads);

        int n = args.length > 0 ? Integer.parseInt(args[0]) : 0;
        int t = args.length > 1 ? Integer.parseInt(args[1]) : 0;
        if (args.length < 2) {
            try (Scanner scan = new Scanner(System.in)) {
                if (args.length == 0) {
                    System.out.println("Digite a ordem das matrizes: ");
                    n = scan.nextInt();
                }
                System.out.println("Digite o número de threads: ");
                t = scan.nextInt();
            }
        }

        if (n <= 0) {
            System.out.println("Tamanho inválido!");
            return;
        }

        if (t <= 0) {
            System.out.println("Número de threads inválido!");
            return;
        }

        // Não há como dividir n linhas entre mais de n threads
        if (t > n) {
            System.out.println("Número de threads maior que o número de linhas, usando " + n + " threads");
            t = n;
        }

        if (t > numMaxThreads) {
            System.out.println("Número de threads maior que o número de processadores, as threads vão disputar os mesmos núcleos");
        }

        double[][] a = gerar(n, 1), b = gerar(n, 2);

        // Aquecimento: executa sem medir, para o JIT da JVM compilar o laço antes da medição
        for (int i = 0; i < AQUECIMENTO; i++) {
            multiplicar(a, b, t);
        }

        // Mede várias repetições e usa a média, para reduzir a variação entre execuções
        double[][] c = null;
        long tempoTotal = 0;
        for (int r = 0; r < REPETICOES; r++) {
            long tempo = System.nanoTime();
            c = multiplicar(a, b, t);
            tempoTotal += System.nanoTime() - tempo;
        }

        System.out.printf("Soma dos elementos da matriz resultado (paralelo, %d threads): %.4f%n", t, somaElementos(c));
        System.out.printf("Tempo médio de execução (%d repetições): %.6f ms%n", REPETICOES, (tempoTotal / (double) REPETICOES) * 0.000001);
    }

    // Soma dos elementos da matriz resultado, para comparar as duas versões
    static double somaElementos(double[][] m) {
        double soma = 0;
        for (double[] linha : m)
            for (double v : linha) soma += v;
        return soma;
    }
}
