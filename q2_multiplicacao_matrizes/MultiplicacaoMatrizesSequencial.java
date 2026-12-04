import java.util.Random;
import java.util.Scanner;

public class MultiplicacaoMatrizesSequencial {

    static final int AQUECIMENTO = 10;
    static final int REPETICOES = 10;

    static double[][] gerar(int n, long semente) {
        Random r = new Random(semente);
        double[][] m = new double[n][n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++)
                m[i][j] = r.nextDouble();
        return m;
    }

    static double[][] multiplicar(double[][] a, double[][] b) {
        int n = a.length;
        double[][] c = new double[n][n];
        for (int i = 0; i < n; i++)
            for (int k = 0; k < n; k++) {
                double aik = a[i][k];
                for (int j = 0; j < n; j++)
                    c[i][j] += aik * b[k][j];
            }
        return c;
    }

    public static void main(String[] args) {
        System.out.println("Processadores disponíveis: " + Runtime.getRuntime().availableProcessors());

        int n;
        if (args.length > 0) {
            n = Integer.parseInt(args[0]);
        } else {
            try (Scanner scan = new Scanner(System.in)) {
                System.out.println("Digite a ordem das matrizes: ");
                n = scan.nextInt();
            }
        }

        if (n <= 0) {
            System.out.println("Tamanho inválido!");
            return;
        }

        double[][] a = gerar(n, 1), b = gerar(n, 2);

        // Aquecimento: executa sem medir, para o JIT da JVM compilar o laço antes da medição
        for (int i = 0; i < AQUECIMENTO; i++) {
            multiplicar(a, b);
        }

        // Mede várias repetições e usa a média, para reduzir a variação entre execuções
        double[][] c = null;
        long tempoTotal = 0;
        for (int r = 0; r < REPETICOES; r++) {
            long tempo = System.nanoTime();
            c = multiplicar(a, b);
            tempoTotal += System.nanoTime() - tempo;
        }

        System.out.printf("Soma dos elementos da matriz resultado (sequencial): %.4f%n", somaElementos(c));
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
