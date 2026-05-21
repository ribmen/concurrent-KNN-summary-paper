package com.victor;

public class KNNService {

    public static double executar() throws Exception {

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

        return KNNBigDataTaxi.estimarPreco(
                "/dataset_taxis_normalizado.csv",
                novoPonto,
                k
        );
    }
}