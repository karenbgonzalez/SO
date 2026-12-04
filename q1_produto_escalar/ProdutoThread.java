public class ProdutoThread extends Thread {
        private long[] vetorA;
        private long[] vetorB;
        private int inicio;
        private int fim;
        private long resultado;

        public ProdutoThread(long[] vetorA, long[] vetorB, int inicio, int fim) {
            this.vetorA = vetorA;
            this.vetorB = vetorB;
            this.inicio = inicio;
            this.fim = fim;
            this.resultado = 0;
        }

        //Calcula o produto escalar de cada parte do vetor
        @Override
        public void run() {
            // Acumula numa variável local e grava no atributo só no final
            long soma = 0;
            for (int i = inicio; i < fim; i++) {
                soma += vetorA[i] * vetorB[i];
            }
            resultado = soma;
        }

        public long getResultado() {
            return resultado;
        }
}
