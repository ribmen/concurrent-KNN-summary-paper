package com.victor;

import org.apache.jmeter.protocol.java.sampler.AbstractJavaSamplerClient;
import org.apache.jmeter.protocol.java.sampler.JavaSamplerContext;
import org.apache.jmeter.samplers.SampleResult;

public class KNNCljSampler extends AbstractJavaSamplerClient {

    @Override
    public SampleResult runTest(JavaSamplerContext context) {
        SampleResult result = new SampleResult();

        try {
            result.sampleStart();
            
            // O ClojureBridge já garante que o arquivo foi lido no bloco static
            Object preco = ClojureBridge.executar();

            result.sampleEnd();
            result.setSuccessful(true);
            result.setResponseMessage("OK");
            result.setResponseData(("Preço: " + preco).getBytes());

        } catch (Exception e) {
            result.sampleEnd();
            result.setSuccessful(false);
            
            String msg = (e.getMessage() != null) ? e.getMessage() : e.toString();
            result.setResponseMessage(msg);
        }
        return result;
    }
}