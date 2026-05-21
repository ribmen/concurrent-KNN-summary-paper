package com.victor;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.PriorityQueue;

public class KNNBigDataTaxi {

    record Vizinho(double distancia, double preco)
            implements Comparable<Vizinho> {

        @Override
        public int compareTo(Vizinho outro) {
            return Double.compare(outro.distancia, this.distancia);
        }
    }

    public static void main(String[] args) throws IOException {

        double[] novoPonto = {
                0.82,
                0.66,
                0.10,
                0.15,
                0.74,
                0.68,
                0.75,
                0.69
        };

        int k = 25;

        System.out.println("Iniciando busca em 40 milhões de registros...");

        long inicio = System.currentTimeMillis();

    double precoEstimado = estimarPreco("/dataset_taxis_normalizado.csv", novoPonto, k);

        long fim = System.currentTimeMillis();

        System.out.println("\n--- Resultado ---");
        System.out.printf("Preço Estimado (USD): %.2f%n", precoEstimado);
        System.out.printf("Tempo: %.2f segundos%n", (fim - inicio) / 1000.0);
    }

    public static double estimarPreco(
            String path,
            double[] alvo,
            int k
    ) throws IOException {
        PriorityQueue<Vizinho> heap = new PriorityQueue<>(k);
        InputStream entrada = KNNBigDataTaxi.class.getResourceAsStream(path);
        if (entrada == null) {
            throw new IOException("Arquivo não encontrado no classpath: " + path);
        }

        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(entrada, StandardCharsets.UTF_8))) {

            br.readLine();
            String linha;
            while ((linha = br.readLine()) != null) {
                try {
                    String[] col = linha.split(",");
                    double[] features = {
                            Double.parseDouble(col[0]),
                            Double.parseDouble(col[1]),
                            Double.parseDouble(col[2]),
                            Double.parseDouble(col[3]),
                            Double.parseDouble(col[4]),
                            Double.parseDouble(col[5]),
                            Double.parseDouble(col[6]),
                            Double.parseDouble(col[7])
                    };
                    double preco = Double.parseDouble(col[8]);
                    double dist = calcularDistancia(features, alvo);
                    if (heap.size() < k) {
                        heap.add(new Vizinho(dist, preco));
                    } else if (dist < heap.peek().distancia) {
                        heap.poll();
                        heap.add(new Vizinho(dist, preco));
                    }
                } catch (Exception ignored) {
                }
            }
        }
        if (heap.isEmpty()) {
            throw new RuntimeException("Nenhum dado foi processado.");
        }
        return heap.stream()
                .mapToDouble(Vizinho::preco)
                .average()
                .orElse(0.0);
    }

    private static double calcularDistancia(
            double[] a,
            double[] b
    ) {

        double soma = 0;

        for (int i = 0; i < a.length; i++) {
            double diff = a[i] - b[i];
            soma += diff * diff;
        }

        return Math.sqrt(soma);
    }
}