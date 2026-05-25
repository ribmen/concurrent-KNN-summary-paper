package com.victor;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class KNNVirtual {
    private static final int CHUNK_SIZE = 50_000;

    record Vizinho(double distancia, double preco) implements Comparable<Vizinho> {
        @Override
        public int compareTo(Vizinho outro) {
            return Double.compare(outro.distancia, this.distancia);
        }
    }

    public static double estimarPreco(String path, double[] alvo, int k) throws Exception {
        // 1. Cria pool de Platform Threads baseado nos núcleos da CPU
        int cores = Runtime.getRuntime().availableProcessors();
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        
        List<Future<PriorityQueue<Vizinho>>> futuros = new ArrayList<>();

        InputStream entrada = KNNPlatform.class.getResourceAsStream(path);
        if (entrada == null) throw new IOException("Arquivo não encontrado: " + path);

        try (BufferedReader br = new BufferedReader(new InputStreamReader(entrada, StandardCharsets.UTF_8))) {
            br.readLine(); // Pula cabeçalho

            String linha;
            List<String> chunk = new ArrayList<>(CHUNK_SIZE);

            // Thread Principal lê o arquivo e despacha lotes (chunks)
            while ((linha = br.readLine()) != null) {
                chunk.add(linha);
                if (chunk.size() == CHUNK_SIZE) {
                    futuros.add(executor.submit(new ProcessadorChunk(chunk, alvo, k)));
                    chunk = new ArrayList<>(CHUNK_SIZE);
                }
            }
            if (!chunk.isEmpty()) {
                futuros.add(executor.submit(new ProcessadorChunk(chunk, alvo, k)));
            }
        }

        // 2. Redução (Merge) das PriorityQueues locais na Global
        PriorityQueue<Vizinho> heapGlobal = new PriorityQueue<>(k);
        for (Future<PriorityQueue<Vizinho>> futuro : futuros) {
            PriorityQueue<Vizinho> heapLocal = futuro.get(); // Aguarda a thread terminar
            for (Vizinho v : heapLocal) {
                if (heapGlobal.size() < k) {
                    heapGlobal.add(v);
                } else if (v.distancia < heapGlobal.peek().distancia) {
                    heapGlobal.poll();
                    heapGlobal.add(v);
                }
            }
        }

        executor.shutdown();

        if (heapGlobal.isEmpty()) throw new RuntimeException("Nenhum dado processado.");

        return heapGlobal.stream().mapToDouble(Vizinho::preco).average().orElse(0.0);
    }

    // Tarefa que cada Thread vai executar
    static class ProcessadorChunk implements Callable<PriorityQueue<Vizinho>> {
        private final List<String> linhas;
        private final double[] alvo;
        private final int k;

        public ProcessadorChunk(List<String> linhas, double[] alvo, int k) {
            this.linhas = linhas;
            this.alvo = alvo;
            this.k = k;
        }

        @Override
        public PriorityQueue<Vizinho> call() {
            PriorityQueue<Vizinho> heapLocal = new PriorityQueue<>(k);
            for (String linha : linhas) {
                try {
                    String[] col = linha.split(",");
                    double[] features = new double[8];
                    for (int i = 0; i < 8; i++) features[i] = Double.parseDouble(col[i]);
                    double preco = Double.parseDouble(col[8]);
                    
                    double dist = calcularDistancia(features, alvo);
                    
                    if (heapLocal.size() < k) {
                        heapLocal.add(new Vizinho(dist, preco));
                    } else if (dist < heapLocal.peek().distancia) {
                        heapLocal.poll();
                        heapLocal.add(new Vizinho(dist, preco));
                    }
                } catch (Exception ignored) {}
            }
            return heapLocal;
        }
    }

    private static double calcularDistancia(double[] a, double[] b) {
        double soma = 0;
        for (int i = 0; i < a.length; i++) {
            double diff = a[i] - b[i];
            soma += diff * diff;
        }
        return Math.sqrt(soma);
    }
}
