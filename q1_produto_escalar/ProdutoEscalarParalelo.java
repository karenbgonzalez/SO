import java.util.Scanner;
import java.util.Random;

public class ProdutoEscalarParalelo {
    
    static final int AQUECIMENTO = 10;
    static final int REPETICOES = 10;

    public static void main(String[] args) {
        Scanner scan = new Scanner(System.in);
        Random rand = new Random(1000000);
        
        int numMaxThreads = Runtime.getRuntime().availableProcessors();
        System.out.println("Processadores disponíveis: " + numMaxThreads);

        System.out.println("Digite o tamanho dos vetores: ");
        int tamanho = scan.nextInt();

        if (tamanho <= 0){
            System.out.println("Tamanho inválido!");
            scan.close();
            return;
        }

        System.out.println("Digite o número de threads: ");
        int numThreads = scan.nextInt();

         if (numThreads <= 0){
            System.out.println("Número de threads inválido!");
            scan.close();
            return;
        }

        if (numThreads > numMaxThreads){
            System.out.println("Número de threads maior que o número de processadores, as threads vão disputar os mesmos núcleos");
        }

        long[] vetorA = new long[tamanho];
        long[] vetorB = new long[tamanho];

        //Preenche os vetores
        for (int i = 0; i < tamanho; i++){ 
            vetorA[i] = rand.nextInt(10000); 
            vetorB[i] = rand.nextInt(10000);
        }

        // Aquecimento: executa algumas vezes sem medir, para o JIT da JVM compilar o laço antes da medição (senão o tempo medido inclui a compilação)
        for (int i = 0; i < AQUECIMENTO; i++){
            calculaProdutoEscalarParalelo(vetorA, vetorB, tamanho, numThreads);
        }

        // Mede várias repetições e usa a média, para reduzir a variação entre execuções
        long produtoEscalar = 0;
        long tempoTotal = 0;
        for (int r = 0; r < REPETICOES; r++){
            long tempo = System.nanoTime();
            produtoEscalar = calculaProdutoEscalarParalelo(vetorA, vetorB, tamanho, numThreads);
            tempoTotal += System.nanoTime() - tempo;
        }

        System.out.println("Produto escalar (paralelo, " + numThreads + " threads): " + produtoEscalar);
        System.out.printf("Tempo médio de execução (%d repetições): %.6f ms%n", REPETICOES, (tempoTotal / (double) REPETICOES) * 0.000001);
       
        scan.close();
    }

    public static long calculaProdutoEscalarParalelo(long[] vetorA, long[] vetorB, int tamanho, int numThreads) {
        
        ProdutoThread[] threads = new ProdutoThread[numThreads];
        int tamanhoPorThread = tamanho / numThreads;

        for (int i=0; i<numThreads; i++) {
            int inicio = i * tamanhoPorThread;
            int fim = inicio + tamanhoPorThread;
            
            // Resto do vetor pega a última thread
            if (i == numThreads - 1) {
                fim = tamanho; 
            }
            threads[i] = new ProdutoThread(vetorA, vetorB, inicio, fim);
            threads[i].start();
        }

        for (int i=0; i<numThreads;i++){
           try {
            threads[i].join();
           } catch (InterruptedException e) {
            System.out.println("Ocorreu um erro na thread " + i);
           }
        }

        long produtoEscalar = 0;
        
        // Soma os resultados de cada thread
        for (int i=0; i<numThreads; i++) {
            produtoEscalar += threads[i].getResultado();
        }
        return produtoEscalar;
    }
}
