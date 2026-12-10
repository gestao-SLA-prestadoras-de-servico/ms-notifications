package com.gestaosla.notificacoes.api;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.gestaosla.notificacoes.eventos.TipoEvento;
import com.gestaosla.notificacoes.persistencia.NotificacaoInterna;
import com.gestaosla.notificacoes.persistencia.NotificacaoInternaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NotificacoesServiceTest {
    private static final String SUB = "sub-opaco-tecnico";
    private static final UUID ID = UUID.fromString("7b8c3859-23ef-459a-91f3-6a26b519b820");
    private static final Instant AGORA = Instant.parse("2026-11-11T13:01:00Z");

    private final NotificacaoInternaRepository repository = mock(NotificacaoInternaRepository.class);
    private final IdentidadeAutenticada identidade = mock(IdentidadeAutenticada.class);
    private final NotificacoesService service = new NotificacoesService(repository, identidade,
            Clock.fixed(AGORA, ZoneOffset.UTC));

    @Test
    void listaNotificacoesDoUsuarioComMetadadosEContagemDeNaoLidas() {
        var criadoEm = AGORA.minusSeconds(60);
        var notificacao = new NotificacaoInterna(SUB, "evento-1", TipoEvento.ATRIBUICAO,
                "chamado-1", "#1", "Sem acesso", null, criadoEm);
        ReflectionTestUtils.setField(notificacao, "id", ID);
        ReflectionTestUtils.setField(notificacao, "lidaEm", AGORA);

        var paginacao = PageRequest.of(2, 2);
        when(identidade.sub()).thenReturn(SUB);
        when(repository.findByDestinatarioSubOrderByCriadoEmDescIdDesc(SUB, paginacao))
                .thenReturn(new PageImpl<>(List.of(notificacao), paginacao, 5));
        when(repository.countByDestinatarioSubAndLidaEmIsNull(SUB)).thenReturn(4L);

        var item = new NotificacaoResponse(ID, TipoEvento.ATRIBUICAO, "chamado-1", "#1", "Sem acesso",
                "Você foi atribuído ao chamado #1 — Sem acesso.", criadoEm, AGORA);
        assertThat(service.listar(2, 2))
                .isEqualTo(new PaginaNotificacoesResponse(List.of(item), 2, 2, 5, 3, 4));
    }

    @ParameterizedTest
    @CsvSource({"-1, 20", "0, 0", "0, 101", "2147483647, 2"})
    void rejeitaPaginacaoInvalidaAntesDeConsultarRepositorio(int pagina, int tamanho) {
        assertThatThrownBy(() -> service.listar(pagina, tamanho)).isInstanceOf(PaginacaoInvalidaException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void marcaComoLidaComIdUsuarioEInstanteDaLeitura() {
        when(identidade.sub()).thenReturn(SUB);
        when(repository.marcarComoLida(ID, SUB, AGORA)).thenReturn(1);

        service.marcarComoLida(ID);

        verify(repository).marcarComoLida(ID, SUB, AGORA);
    }

    @Test
    void informaNotificacaoNaoEncontradaQuandoNenhumaLinhaEAtualizada() {
        when(identidade.sub()).thenReturn(SUB);
        when(repository.marcarComoLida(ID, SUB, AGORA)).thenReturn(0);

        assertThatThrownBy(() -> service.marcarComoLida(ID)).isInstanceOf(NotificacaoNaoEncontradaException.class);
        verify(repository).marcarComoLida(ID, SUB, AGORA);
    }
}
