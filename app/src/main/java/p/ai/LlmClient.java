package p.ai;

import java.io.IOException;

public interface LlmClient {
    String generate(String prompt, String apiKey, String model) throws IOException;
    default String generate(String prompt,String apiKey,String model,CancellationToken token)throws IOException{token.throwIfCancelled();String response=generate(prompt,apiKey,model);token.throwIfCancelled();return response;}
}
