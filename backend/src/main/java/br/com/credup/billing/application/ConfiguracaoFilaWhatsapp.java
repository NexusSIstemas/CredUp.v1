package br.com.credup.billing.application;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
@ConditionalOnProperty(prefix = "app.whatsapp.evolution-go", name = "enabled", havingValue = "true")
public class ConfiguracaoFilaWhatsapp {
    public static final String EXCHANGE = "credup.whatsapp";
    public static final String EXCHANGE_RETRY = "credup.whatsapp.retry";
    public static final String FILA_ENVIO = "credup.whatsapp.envios";
    public static final String FILA_RETRY = "credup.whatsapp.retentativas";
    public static final String FILA_FALHAS = "credup.whatsapp.falhas";
    public static final String EXCHANGE_ADMIN = "credup.whatsapp.admin";
    public static final String EXCHANGE_ADMIN_RETRY = "credup.whatsapp.admin.retry";
    public static final String FILA_ADMIN = "credup.whatsapp.admin.envios";
    public static final String FILA_ADMIN_RETRY = "credup.whatsapp.admin.retentativas";
    public static final String ROTA_ADMIN = "admin.envio";
    public static final String ROTA_ADMIN_RETRY = "admin.retry";
    public static final String ROTA_ENVIO = "envio";
    public static final String ROTA_RETRY = "retry";
    public static final String ROTA_FALHA = "falha";

    @Bean
    DirectExchange exchangeWhatsapp() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    DirectExchange exchangeRetentativaWhatsapp() {
        return new DirectExchange(EXCHANGE_RETRY, true, false);
    }

    @Bean
    DirectExchange exchangeAdminWhatsapp() {
        return new DirectExchange(EXCHANGE_ADMIN, true, false);
    }

    @Bean
    DirectExchange exchangeAdminRetentativaWhatsapp() {
        return new DirectExchange(EXCHANGE_ADMIN_RETRY, true, false);
    }

    @Bean
    Queue filaEnvioWhatsapp() {
        return QueueBuilder.durable(FILA_ENVIO).build();
    }

    @Bean
    Queue filaRetentativaWhatsapp() {
        return QueueBuilder.durable(FILA_RETRY)
                .withArguments(Map.of(
                        "x-message-ttl", 60000,
                        "x-dead-letter-exchange", EXCHANGE,
                        "x-dead-letter-routing-key", ROTA_ENVIO))
                .build();
    }

    @Bean
    Queue filaFalhasWhatsapp() {
        return QueueBuilder.durable(FILA_FALHAS).build();
    }

    @Bean
    Queue filaAdminWhatsapp() {
        return QueueBuilder.durable(FILA_ADMIN).build();
    }

    @Bean
    Queue filaAdminRetentativaWhatsapp() {
        return QueueBuilder.durable(FILA_ADMIN_RETRY)
                .withArguments(Map.of(
                        "x-message-ttl", 60000,
                        "x-dead-letter-exchange", EXCHANGE_ADMIN,
                        "x-dead-letter-routing-key", ROTA_ADMIN))
                .build();
    }

    @Bean
    Declarables vinculacoesWhatsapp() {
        return new Declarables(
                BindingBuilder.bind(filaEnvioWhatsapp()).to(exchangeWhatsapp()).with(ROTA_ENVIO),
                BindingBuilder.bind(filaRetentativaWhatsapp()).to(exchangeRetentativaWhatsapp()).with(ROTA_RETRY),
                BindingBuilder.bind(filaFalhasWhatsapp()).to(exchangeWhatsapp()).with(ROTA_FALHA),
                BindingBuilder.bind(filaAdminWhatsapp()).to(exchangeAdminWhatsapp()).with(ROTA_ADMIN),
                BindingBuilder.bind(filaAdminRetentativaWhatsapp())
                        .to(exchangeAdminRetentativaWhatsapp()).with(ROTA_ADMIN_RETRY));
    }

    @Bean
    MessageConverter conversorMensagemWhatsapp() {
        return new Jackson2JsonMessageConverter();
    }
}
