import java.util.Scanner;
import java.util.Random;

public class ProdutoEscalarSequencial {
    static final int AQUECIMENTO = 10;
    static final int REPETICOES = 10;

    public static void main(String[] args) {
        Scanner scan = new Scanner(System.in);
        Random rand = new Random(1000000);

        System.out.println("Processadores disponíveis: " + Runtime.getRuntime().availableProcessors());

        System.out.println("Digite o tamanho dos vetores: ");
        int tamanho = scan.nextInt();

        if (tamanho <= 0){
            System.out.println("Tamanho inválido!");
            scan.close();
            return;
        }

        long[] vetorA = new long[tamanho];
        long[] vetorB = new long[tamanho];

        for (int i = 0; i < tamanho; i++){ 
            vetorA[i] = rand.nextInt(10000); 
            vetorB[i] = rand.nextInt(10000);
        }

        // Aquecimento: executa algumas vezes sem medir, para o JIT da JVM
        // compilar o laço antes da medição (senão o tempo medido inclui a compilação)
        for (int i = 0; i < AQUECIMENTO; i++){
            calculaProdutoEscalar(vetorA, vetorB, tamanho);
        }

        // Mede várias repetições e usa a média, para reduzir a variação entre execuções
        long produtoEscalar = 0;
        long tempoTotal = 0;
        for (int r = 0; r < REPETICOES; r++){
            long tempo = System.nanoTime();
            produtoEscalar = calculaProdutoEscalar(vetorA, vetorB, tamanho);
            tempoTotal += System.nanoTime() - tempo;
        }

        System.out.println("Produto escalar (sequencial): " + produtoEscalar);
        System.out.printf("Tempo médio de execução (%d repetições): %.6f ms%n", REPETICOES, (tempoTotal / (double) REPETICOES) * 0.000001);
       
        scan.close();
    }

    public static long calculaProdutoEscalar(long[] vetorA, long[] vetorB, int tamanho) {
        
        long produtoEscalar = 0;
            
        for (int i = 0; i < tamanho; i++){
            produtoEscalar += vetorA[i] * vetorB[i];
        }
        return produtoEscalar;
    }
    
}

