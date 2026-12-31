package fairground.oop;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException.UnprocessableContent;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class HttpBankClient implements BankClient {
  private static final Logger log = LoggerFactory.getLogger(HttpBankClient.class);

  private record Session(String sessionId) {}
  private record Transfer(long netCents, String memo) {}
  private record Accepted(String reference) {}
  private record Declined(String code) {}

  // Worst case: 1 s to open + 4 attempts of 2 s + 0.7 s of waiting = 9.7 s.
  private final RetryTemplate retry = new RetryTemplate(RetryPolicy.builder()
      .includes(BankUnavailableException.class)
      .maxRetries(3)
      .delay(Duration.ofMillis(100))
      .multiplier(2)
      .build());
  private final RestClient sessions;
  private final RestClient transfers;

  HttpBankClient(@Value("${bank.url}") String url) {
    var http = HttpClient.newHttpClient();
    this.sessions = client(http, url, Duration.ofSeconds(1));
    this.transfers = client(http, url, Duration.ofSeconds(2));
  }

  private static RestClient client(HttpClient http, String url, Duration timeout) {
    var factory = new JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(timeout);
    return RestClient.builder().baseUrl(url).requestFactory(factory).build();
  }

  @Override
  public String transfer(Payout payout) {
    String session = openSession();
    try {
      return retry.invoke(() -> attempt(session, payout));
    } finally {
      closeSession(session);
    }
  }

  private String openSession() {
    return answered(() -> sessions.post().uri("/sessions")
        .retrieve().requiredBody(Session.class).sessionId());
  }

  private String attempt(String session, Payout payout) {
    return answered(() -> transfers.post().uri("/sessions/{id}/transfers", session)
        .header("Idempotency-Key", payout.getId().toString())
        .body(new Transfer(payout.getNetCents(), payout.getMemo()))
        .retrieve().requiredBody(Accepted.class).reference());
  }

  private static String answered(Supplier<String> call) {
    try {
      return call.get();
    } catch (UnprocessableContent e) {
      throw new BankDeclinedException(e.getResponseBodyAs(Declined.class).code());
    } catch (RestClientException e) {
      throw new BankUnavailableException(e);
    }
  }

  private void closeSession(String session) {
    try {
      sessions.delete().uri("/sessions/{id}", session).retrieve().toBodilessEntity();
    } catch (RestClientException e) {
      log.warn("Could not close bank session: {}", e.getMessage());
    }
  }
}
