package com.victor;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 3)
@Measurement(iterations = 5)
@Fork(1)
@State(Scope.Benchmark)
public class KNNBigDataTaxiBenchmark {

    private double[] novoPonto;
    private int k;

    @Setup(Level.Trial)
    public void setup() {
        novoPonto = new double[] {
                0.82,
                0.66,
                0.10,
                0.15,
                0.74,
                0.68,
                0.75,
                0.69
        };
        k = 25;
    }

    @Benchmark
    public double estimarPrecoCompleto() throws IOException {
        return KNNBigDataTaxi.estimarPreco("/dataset_taxis_normalizado.csv", novoPonto, k);
    }
}