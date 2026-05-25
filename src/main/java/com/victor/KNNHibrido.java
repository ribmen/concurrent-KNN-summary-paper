package com.victor;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.*;

public class KNNHibrido {

    private static final int CHUNK_SIZE = 50_000;
    private static final int QUANTIDADE_ATRIBUTOS = 8;
    // Pílula envenenada para avisar as threads de CPU que o arquivo acabou
    private static final List<String> POISON_PILL = Collections.emptyList();

    record Vizinho(double distancia, double preco) implements Comparable<Vizinho> {
        @Override
        public int compareTo(Vizinho outro) {
            // PriorityQueue ordena do menor para o maior, mas queremos um Max-Heap
            // para manter apenas os 'k' menores, removendo o maior no topo.
            return Double.compare(outro.distancia, this.distancia);
        }
    }

    public static double estimarPreco(String path, double[] alvo, int k) throws Exception {
        
        // Fila segura com tamanho limitado a 100 para controle estrito de memória
        BlockingQueue<List<String>> filaDeTrabalho = new ArrayBlockingQueue<>(100);

        // Executor Híbrido
        ExecutorService virtualIoExecutor = Executors.newVirtualThreadPerTaskExecutor();
        int cores = Runtime.getRuntime().availableProcessors();
        ExecutorService platformCpuExecutor = Executors.newFixedThreadPool(cores);

        // 1. [VIRTUAL THREAD] - Produtora (Lê I/O Bloqueante)
        virtualIoExecutor.submit(() -> {
            try (InputStream entrada = KNNHibrido.class.getResourceAsStream(path);
                 BufferedReader br = new BufferedReader(new InputStreamReader(entrada, StandardCharsets.UTF_8))) {
                br.readLine(); // Pula o cabeçalho
                String linha;
                List<String> chunk = new ArrayList<>(CHUNK_SIZE);
                while ((linha = br.readLine()) != null) {
                    chunk.add(linha);
                    if (chunk.size() == CHUNK_SIZE) {
                        filaDeTrabalho.put(chunk); // Bloqueia se a fila estiver cheia
                        chunk = new ArrayList<>(CHUNK_SIZE);
                    }
                }
                if (!chunk.isEmpty()) filaDeTrabalho.put(chunk);
                filaDeTrabalho.put(POISON_PILL); // Avisa que acabou
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        // 2. [PLATFORM THREADS] - Consumidoras (Calculam CPU)
        List<Callable<PriorityQueue<Vizinho>>> tarefasCpu = new ArrayList<>();
        for (int i = 0; i < cores; i++) {
            tarefasCpu.add(() -> {
                PriorityQueue<Vizinho> heapLocal = new PriorityQueue<>(k);
                while (true) {
                    List<String> chunk = filaDeTrabalho.take(); // Espera dados da fila
                    if (chunk == POISON_PILL) {
                        filaDeTrabalho.put(POISON_PILL); // Devolve para as próximas threads verem
                        break;
                    }
                    processarChunk(chunk, alvo, k, heapLocal);
                }
                return heapLocal;
            });
        }

        // Submete todas as tarefas de CPU em paralelo e aguarda a conclusão
        List<Future<PriorityQueue<Vizinho>>> futuros = platformCpuExecutor.invokeAll(tarefasCpu);

        // 3. Thread Main (Merge Final)
        PriorityQueue<Vizinho> heapGlobal = new PriorityQueue<>(k);
        for (Future<PriorityQueue<Vizinho>> futuro : futuros) {
            for (Vizinho v : futuro.get()) {
                if (heapGlobal.size() < k) {
                    heapGlobal.add(v);
                } else if (v.distancia < heapGlobal.peek().distancia) {
                    heapGlobal.poll();
                    heapGlobal.add(v);
                }
            }
        }

        virtualIoExecutor.shutdown();
        platformCpuExecutor.shutdown();

        return heapGlobal.stream().mapToDouble(Vizinho::preco).average().orElse(0.0);
    }

    private static void processarChunk(List<String> linhas, double[] alvo, int k, PriorityQueue<Vizinho> heapLocal) {
        for (String linha : linhas) {
            try {
                int len = linha.length();
                int start = 0;
                double sqDist = 0.0;
                int idx = 0;

                // Extrai os atributos via varredura por índices de vírgulas
                while (idx < QUANTIDADE_ATRIBUTOS) {
                    int commaIdx = linha.indexOf(',', start);
                    double val = Double.parseDouble(linha.substring(start, commaIdx));
                    double diff = val - alvo[idx];
                    sqDist += diff * diff;
                    
                    start = commaIdx + 1;
                    idx++;
                }

                // Se a distância quadrática já for maior ou igual ao pior vizinho do heap cheio,
                // podemos descartar a linha imediatamente antes de parsear o preço (Short-circuit)
                if (heapLocal.size() == k && sqDist >= heapLocal.peek().distancia) {
                    continue;
                }

                // Extrai o último elemento (Preço)
                int commaIdx = linha.indexOf(',', start);
                int endIdx = (commaIdx == -1) ? len : commaIdx;
                double preco = Double.parseDouble(linha.substring(start, endIdx));

                // Atualiza o Heap local
                if (heapLocal.size() < k) {
                    heapLocal.add(new Vizinho(sqDist, preco));
                } else {
                    heapLocal.poll();
                    heapLocal.add(new Vizinho(sqDist, preco));
                }

            } catch (Exception ignored) {}
        }
    }
}