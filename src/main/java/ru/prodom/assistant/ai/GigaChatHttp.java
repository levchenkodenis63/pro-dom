package ru.prodom.assistant.ai;

import okhttp3.OkHttpClient;
import org.springframework.http.client.OkHttp3ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;

/**
 * HTTP-клиент для GigaChat на базе OkHttp. JSSE (JDK HttpClient / HttpURLConnection) не завершает
 * TLS-рукопожатие с серверами GigaChat (ngw.devices.sberbank.ru), а OkHttp справляется.
 * Опционально trust-all (флаг {@code prodom.ai.trust-all-ssl}) для сред без импортированного
 * корневого сертификата НУЦ Минцифры.
 */
final class GigaChatHttp {

    private GigaChatHttp() { }

    static RestClient.Builder builder(boolean trustAll) {
        OkHttpClient.Builder b = new OkHttpClient.Builder()
                .connectTimeout(Duration.ofSeconds(20))
                .readTimeout(Duration.ofSeconds(60));
        if (trustAll) {
            try {
                TrustManager[] managers = new TrustManager[]{ new X509TrustManager() {
                    public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                    public void checkClientTrusted(X509Certificate[] chain, String authType) { }
                    public void checkServerTrusted(X509Certificate[] chain, String authType) { }
                }};
                SSLContext ssl = SSLContext.getInstance("TLS");
                ssl.init(null, managers, new SecureRandom());
                b.sslSocketFactory(ssl.getSocketFactory(), (X509TrustManager) managers[0]);
                b.hostnameVerifier((host, session) -> true);
            } catch (Exception e) {
                throw new IllegalStateException("Не удалось собрать trust-all SSL", e);
            }
        }
        return RestClient.builder().requestFactory(new OkHttp3ClientHttpRequestFactory(b.build()));
    }
}
