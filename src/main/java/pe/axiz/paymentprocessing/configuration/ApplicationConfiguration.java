package pe.axiz.paymentprocessing.configuration;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.axiz.paymentprocessing.payment.domain.service.PaymentAuthorizationPolicy;
import pe.axiz.paymentprocessing.payment.domain.service.PaymentFactory;

@Configuration
public class ApplicationConfiguration {

    @Bean
    PaymentFactory paymentFactory() {
        return new PaymentFactory();
    }

    @Bean
    PaymentAuthorizationPolicy paymentAuthorizationPolicy() {
        return new PaymentAuthorizationPolicy();
    }

    @Bean
    Clock utcClock() {
        return Clock.systemUTC();
    }
}
