(ns com.victor.knn-taxi-concorrente-virtual
  (:require [clojure.java.io :as io])
  (:import [java.io BufferedReader]
           [java.util.concurrent Executors Future]))

(def ^:const quantidade-atributos 8)
(def ^:const chunk-size 50000)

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

(defn processar-chunk [chunk ^doubles alvo k]
  (let [dists (double-array k Double/MAX_VALUE)
        prices (double-array k 0.0)]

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

    [dists prices]))

(defn estimar-preco [caminho-csv alvo-vec k]

  (let [k (int k)
        alvo (double-array alvo-vec)
        recurso (io/resource caminho-csv)]

    (when-not recurso
      (throw (ex-info "Arquivo não encontrado"
                      {:arquivo caminho-csv})))

    (with-open [^BufferedReader reader
                (BufferedReader. (io/reader recurso))

                executor
                (Executors/newVirtualThreadPerTaskExecutor)]

      (let [linhas (drop 1 (line-seq reader))
            chunks (partition-all chunk-size linhas)

            ;; Submete cada chunk para uma Virtual Thread
            futures
            (mapv
             #(.submit executor
                       ^Callable
                       (fn []
                         (processar-chunk % alvo k)))
             chunks)

            ;; Aguarda resultados
            resultados
            (map #(.get ^Future %) futures)

            estado-inicial
            [(double-array k Double/MAX_VALUE)
             (double-array k 0.0)]

            merge-final
            (reduce #(merge-heaps k %1 %2)
                    estado-inicial
                    resultados)

            ^doubles final-dists (first merge-final)
            ^doubles final-prices (second merge-final)]

        (let [valid-count
              (loop [i 0 c 0]
                (if (< i k)
                  (if (< (aget final-dists i)
                         Double/MAX_VALUE)
                    (recur (inc i) (inc c))
                    (recur (inc i) c))
                  c))]

          (if (zero? valid-count)

            (throw
             (ex-info "Nenhum dado válido processado."
                      {:arquivo caminho-csv}))

            (let [sum
                  (loop [i 0 s 0.0]
                    (if (< i valid-count)
                      (recur (inc i)
                             (+ s (aget final-prices i)))
                      s))]

              (/ sum valid-count))))))))