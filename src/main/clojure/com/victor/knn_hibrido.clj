(ns com.victor.knn-hibrido
  (:require [clojure.java.io :as io])
  (:import [java.io BufferedReader]
           [java.util.concurrent
            Executors
            ArrayBlockingQueue
            TimeUnit
            Future]))

(def ^:const quantidade-atributos 8)
(def ^:const chunk-size 50000)

;; Objeto sentinela (Poison Pill) para sinalizar o fim do arquivo
(def poison-pill ::EOF)

(defn processar-chunk [chunk ^doubles alvo k dists prices]
  (doseq [^String linha chunk]
    (try
      (let [len (.length linha)]
        (loop [idx (int 0)
               start (int 0)
               sq-dist 0.0]

          (if (< idx quantidade-atributos)
            (let [comma-idx (.indexOf linha (int \,) start)
                  val (Double/parseDouble
                       (.substring linha start comma-idx))
                  diff (- val (aget alvo idx))]
              (recur (unchecked-inc-int idx)
                     (unchecked-inc-int comma-idx)
                     (+ sq-dist (* diff diff))))

            (let [comma-idx (.indexOf linha (int \,) start)
                  end-idx (if (neg? comma-idx) len comma-idx)
                  preco (Double/parseDouble
                         (.substring linha start end-idx))]

              (when (< sq-dist (aget dists (dec k)))
                (loop [i (dec k)]
                  (if (and (pos? i)
                           (< sq-dist (aget dists (dec i))))
                    (do
                      (aset dists i (aget dists (dec i)))
                      (aset prices i (aget prices (dec i)))
                      (recur (dec i)))
                    (do
                      (aset dists i sq-dist)
                      (aset prices i preco)))))))))
      (catch Exception _)))
  [dists prices])

(defn merge-heaps [k [^doubles dists-a ^doubles prices-a]
                   [^doubles dists-b ^doubles prices-b]]
  (dotimes [j k]
    (let [sq-dist (aget dists-b j)
          preco (aget prices-b j)]
      (when (< sq-dist (aget dists-a (dec k)))
        (loop [i (dec k)]
          (if (and (pos? i) (< sq-dist (aget dists-a (dec i))))
            (do
              (aset dists-a i (aget dists-a (dec i)))
              (aset prices-a i (aget prices-a (dec i)))
              (recur (dec i)))
            (do
              (aset dists-a i sq-dist)
              (aset prices-a i preco)))))))
  [dists-a prices-a])

(defn estimar-preco [caminho-csv alvo-vec k]
  (let [k (int k)
        alvo (double-array alvo-vec)
        recurso (io/resource caminho-csv)
        cores (.availableProcessors (Runtime/getRuntime))

        ;; Fila segura de tamanho 100 para controle estrito de memória
        ^ArrayBlockingQueue fila-trabalho (ArrayBlockingQueue. 100)

        ;; Executors dedicados para a arquitetura híbrida
        virtual-io-executor (Executors/newVirtualThreadPerTaskExecutor)
        platform-cpu-executor (Executors/newFixedThreadPool cores)]

    ;; 1. [VIRTUAL THREAD] - Produtora (Leitura e Streaming de Chunks)
    (.submit virtual-io-executor
             ^Runnable
             (fn []
               (try
                 (with-open [^BufferedReader reader (BufferedReader. (io/reader recurso))]
                   (let [linhas (drop 1 (line-seq reader))
                         chunks (partition-all chunk-size linhas)]
                     (doseq [chunk chunks]
                       (.put fila-trabalho chunk))
                     ;; Envia a pílula envenenada ao finalizar
                     (.put fila-trabalho poison-pill)))
                 (catch Exception e
                   (.printStackTrace e)))))

    ;; 2. [PLATFORM THREADS] - Consumidoras (Loop infinito de processamento de CPU)
    (let [tarefas-cpu
          (repeatedly
           cores
           #(fn []
              ;; Cada Platform Thread possui e mutaciona seu próprio heap local
              (let [dists (double-array k Double/MAX_VALUE)
                    prices (double-array k 0.0)]
                (loop []
                  (let [chunk (.take fila-trabalho)]
                    (if (identical? chunk poison-pill)
                      (do
                        ;; Devolve para a fila para que as outras threads saibam do fim
                        (.put fila-trabalho poison-pill)
                        [dists prices])
                      (do
                        (processar-chunk chunk alvo k dists prices)
                        (recur))))))))

          ;; Submete todas as tarefas ao pool de CPU em paralelo
          futures (.invokeAll platform-cpu-executor tarefas-cpu)

          ;; 3. Thread Main - Coleta e Merge Final
          estado-global [(double-array k Double/MAX_VALUE)
                         (double-array k 0.0)]

          resultado-final
          (reduce
           (fn [acc ^Future f]
             (merge-heaps k acc (.get f)))
           estado-global
           futures)]

      ;; Shutdown limpo de ambos os pools
      (.shutdown virtual-io-executor)
      (.shutdown platform-cpu-executor)

      resultado-final)))