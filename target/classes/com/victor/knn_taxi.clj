(ns com.victor.knn-taxi
  (:require [clojure.java.io :as io])
  (:import [java.io BufferedReader]))

(def ^:const quantidade-atributos 8)

(defn estimar-preco [caminho-csv alvo-vec k]
  (let [k (int k)
        alvo (double-array alvo-vec)
        ;; Usamos arrays de double puros em vez de objetos para evitar "boxing"
        dists (double-array k Double/MAX_VALUE)
        prices (double-array k 0.0)
        recurso (io/resource caminho-csv)]

    (when-not recurso
      (throw (ex-info "Arquivo não encontrado no classpath" {:arquivo caminho-csv})))

    (with-open [^BufferedReader reader (java.io.BufferedReader. (io/reader recurso))]
      (.readLine reader) ;; Pular o cabeçalho

      (loop []
        (when-let [^String linha (.readLine reader)]
          (try
            (let [len (.length linha)]
              (loop [idx (int 0)
                     start (int 0)
                     sq-dist 0.0]
                (if (< idx quantidade-atributos)
                  ;; 1. Extração manual via índice (sem alocar arrays de split)
                  (let [comma-idx (.indexOf linha (int \,) start)
                        ;; Extraímos e já fazemos o parse direto
                        val (Double/parseDouble (.substring linha start comma-idx))
                        diff (- val (aget alvo idx))]
                    ;; 2. Acumulamos a distância ao quadrado
                    (recur (unchecked-inc-int idx)
                           (unchecked-inc-int comma-idx)
                           (+ sq-dist (* diff diff))))

                  ;; 3. Após ler os 8 atributos, lemos o preço (a 9ª coluna)
                  (let [comma-idx (.indexOf linha (int \,) start)
                        end-idx (if (neg? comma-idx) len comma-idx)
                        preco (Double/parseDouble (.substring linha start end-idx))]

                    ;; 4. Atualização inline do Top-K (Insertion Sort em array primitivo)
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
            (catch Exception _)) ;; Ignora linhas malformadas silenciosamente
          (recur))))

    ;; 5. Cálculo final da média dos vizinhos válidos
    (let [valid-count (loop [i 0 c 0]
                        (if (< i k)
                          (if (< (aget dists i) Double/MAX_VALUE)
                            (recur (inc i) (inc c))
                            (recur (inc i) c))
                          c))]
      (if (zero? valid-count)
        (throw (ex-info "Nenhum dado válido processado." {:arquivo caminho-csv}))
        (let [sum (loop [i 0 s 0.0]
                    (if (< i valid-count)
                      (recur (inc i) (+ s (aget prices i)))
                      s))]
          (/ sum valid-count))))))

(defn -main [& _]
  (let [alvo [0.82 0.66 0.10 0.15 0.74 0.68 0.75 0.69]
        k 25
        arquivo "dataset_taxis_normalizado.csv"
        inicio (System/currentTimeMillis)]
    (println "Iniciando busca otimizada (serial) em 40 milhões de registros...")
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