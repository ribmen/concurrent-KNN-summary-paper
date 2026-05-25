(ns com.victor.knn-taxi-concorrente-platform
  (:require [clojure.java.io :as io])
  (:import [java.io BufferedReader]))

(def ^:const quantidade-atributos 8)
(def ^:const chunk-size 50000)

;; Função auxiliar para unir dois Top-K arrays
(defn merge-heaps [k [^doubles dists-a ^doubles prices-a] [^doubles dists-b ^doubles prices-b]]
  ;; Itera sobre o lote B e insere no lote A se a distância for menor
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

;; Função que cada Thread executará em paralelo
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
              ;; 1. Extração manual (sua otimização serial mantida)
              (let [comma-idx (.indexOf linha (int \,) start)
                    val (Double/parseDouble (.substring linha start comma-idx))
                    diff (- val (aget alvo idx))]
                (recur (unchecked-inc-int idx)
                       (unchecked-inc-int comma-idx)
                       (+ sq-dist (* diff diff))))

              ;; 2. Extração do preço
              (let [comma-idx (.indexOf linha (int \,) start)
                    end-idx (if (neg? comma-idx) len comma-idx)
                    preco (Double/parseDouble (.substring linha start end-idx))]

                ;; 3. Atualização do Top-K local
                (when (< sq-dist (aget dists (dec k)))
                  (loop [i (dec k)]
                    (if (and (pos? i) (< sq-dist (aget dists (dec i))))
                      (do
                        (aset dists i (aget dists (dec i)))
                        (aset prices i (aget prices (dec i)))
                        (recur (dec i)))
                      (do
                        (aset dists i sq-dist)
                        (aset prices i preco)))))))))
        (catch Exception _))) ;; Ignora linhas malformadas silenciosamente
    [dists prices]))

(defn estimar-preco [caminho-csv alvo-vec k]
  (let [k (int k)
        alvo (double-array alvo-vec)
        recurso (io/resource caminho-csv)]

    (when-not recurso
      (throw (ex-info "Arquivo não encontrado no classpath" {:arquivo caminho-csv})))

    (with-open [^BufferedReader reader (java.io.BufferedReader. (io/reader recurso))]
      (let [;; Pula o cabeçalho e cria uma Lazy Sequence das linhas
            linhas (drop 1 (line-seq reader))

            ;; Agrupa as linhas em lotes de 50 mil (evita estourar a RAM)
            chunks (partition-all chunk-size linhas)

            ;; O pmap é a mágica aqui: executa 'processar-chunk' em paralelo usando threads
            resultados-paralelos (pmap #(processar-chunk % alvo k) chunks)

            ;; Reduz todos os arrays resultantes num único par [dists, prices] global
            estado-inicial [(double-array k Double/MAX_VALUE) (double-array k 0.0)]
            merge-final (reduce #(merge-heaps k %1 %2) estado-inicial resultados-paralelos)

            ^doubles final-dists (first merge-final)
            ^doubles final-prices (second merge-final)]

        ;; 5. Cálculo final da média (executado apenas uma vez no final)
        (let [valid-count (loop [i 0 c 0]
                            (if (< i k)
                              (if (< (aget final-dists i) Double/MAX_VALUE)
                                (recur (inc i) (inc c))
                                (recur (inc i) c))
                              c))]
          (if (zero? valid-count)
            (throw (ex-info "Nenhum dado válido processado." {:arquivo caminho-csv}))
            (let [sum (loop [i 0 s 0.0]
                        (if (< i valid-count)
                          (recur (inc i) (+ s (aget final-prices i)))
                          s))]
              (/ sum valid-count))))))))

(defn -main [& _]
  (let [alvo [0.82 0.66 0.10 0.15 0.74 0.68 0.75 0.69]
        k 25
        arquivo "dataset_taxis_normalizado.csv"
        inicio (System/currentTimeMillis)]
    (println "Iniciando busca concorrente (Clojure) em 40 milhões de registros...")
    (let [resultado (estimar-preco arquivo alvo k)]
      (printf "\nPreço Estimado (USD): %.2f\n" resultado)
      (printf "Tempo: %.2f segundos\n"
              (/ (- (System/currentTimeMillis) inicio) 1000.0))
      (flush))))

(defn executar []
  (let [alvo [0.82 0.66 0.10 0.15 0.74 0.68 0.75 0.69]
        k 25
        arquivo "dataset_taxis_normalizado.csv"]
    (estimar-preco arquivo alvo k)))