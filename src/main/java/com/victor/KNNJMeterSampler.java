package com.victor;

import org.apache.jmeter.protocol.java.sampler.AbstractJavaSamplerClient;
import org.apache.jmeter.protocol.java.sampler.JavaSamplerContext;
import org.apache.jmeter.samplers.SampleResult;

public class KNNJMeterSampler extends AbstractJavaSamplerClient {

    @Override
    public SampleResult runTest(JavaSamplerContext context) {

        SampleResult result = new SampleResult();

        try {

            result.sampleStart();

            double preco = KNNService.executar();

            result.sampleEnd();

            result.setSuccessful(true);
            result.setResponseMessage("OK");
            result.setResponseData(
                    ("Preço: " + preco).getBytes()
            );

        } catch (Exception e) {

            result.sampleEnd();

            result.setSuccessful(false);
            result.setResponseMessage(e.getMessage());
        }

        return result;
    }
}