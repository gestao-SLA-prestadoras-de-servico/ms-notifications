package com.gestaosla.notificacoes.config;

import java.time.Duration;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class SmtpPropertiesTest {
    private static final Duration ESPERA = Duration.ofSeconds(15);
    private static final Duration INTERVALO = Duration.ofSeconds(1);

    @ParameterizedTest(name = "{0}")
    @MethodSource("configuracoesInvalidas")
    void rejeitaConfiguracaoInvalida(String caso, int janela, int minimo, float taxa,
            Duration espera, Duration intervalo) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SmtpProperties(true, janela, minimo, taxa, espera, intervalo));
    }

    static Stream<Arguments> configuracoesInvalidas() {
        return Stream.of(
                arguments("janela vazia", 0, 1, 50f, ESPERA, INTERVALO),
                arguments("mínimo de chamadas igual a zero", 3, 0, 50f, ESPERA, INTERVALO),
                arguments("mínimo de chamadas maior que a janela", 3, 4, 50f, ESPERA, INTERVALO),
                arguments("taxa indefinida", 3, 2, Float.NaN, ESPERA, INTERVALO),
                arguments("taxa infinita", 3, 2, Float.POSITIVE_INFINITY, ESPERA, INTERVALO),
                arguments("taxa igual a zero", 3, 2, 0f, ESPERA, INTERVALO),
                arguments("taxa acima de 100", 3, 2, 101f, ESPERA, INTERVALO),
                arguments("espera ausente", 3, 2, 50f, null, INTERVALO),
                arguments("espera negativa", 3, 2, 50f, Duration.ofSeconds(-1), INTERVALO),
                arguments("espera igual a zero", 3, 2, 50f, Duration.ZERO, INTERVALO),
                arguments("intervalo ausente", 3, 2, 50f, ESPERA, null),
                arguments("intervalo negativo", 3, 2, 50f, ESPERA, Duration.ofMillis(-1)),
                arguments("intervalo positivo inferior a 1 ms", 3, 2, 50f, ESPERA, Duration.ofNanos(999_999)));
    }

    @ParameterizedTest
    @ValueSource(floats = {Float.MIN_VALUE, 100f})
    void aceitaLimitesValidos(float taxa) {
        assertThatNoException()
                .isThrownBy(() -> new SmtpProperties(true, 1, 1, taxa, Duration.ofNanos(1), Duration.ofMillis(1)));
    }
}
