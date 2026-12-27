package one.conversor;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ConversorTest {
    private static final String RESPOSTA =
            "{\"result\":\"success\",\"base_code\":\"USD\",\"conversion_rates\":{\"BRL\":5.125}}";
    private final ByteArrayOutputStream saida = new ByteArrayOutputStream();
    private final ByteArrayOutputStream erros = new ByteArrayOutputStream();
    private final AtomicInteger consultas = new AtomicInteger();
    private HttpServer servidor;
    private URI base;
    private ConversorMoedas servico;

    @BeforeEach
    void iniciar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        base = URI.create("http://127.0.0.1:" + servidor.getAddress().getPort() + "/latest/");
        servico = new ConversorMoedas(base, "teste", 3000);
    }

    @AfterEach
    void parar() {
        servidor.stop(0);
    }

    private void responder(int status, String corpo) {
        servidor.createContext("/", troca -> {
            try (troca) {
                consultas.incrementAndGet();
                if (!"/latest/USD".equals(troca.getRequestURI().toString())
                        || !"Bearer teste".equals(troca.getRequestHeaders().getFirst("Authorization"))) {
                    troca.sendResponseHeaders(400, -1);
                    return;
                }
                byte[] dados = corpo.getBytes(StandardCharsets.UTF_8);
                troca.getResponseHeaders().set("Location", base + "outra");
                troca.sendResponseHeaders(status, dados.length);
                troca.getResponseBody().write(dados);
            }
        });
        servidor.start();
    }

    private void menu(String texto) {
        PontoDeEntrada.executar(new Scanner(texto), new PrintStream(saida), new PrintStream(erros), servico);
    }

    @ParameterizedTest
    @CsvSource({"1,1.005,BRL,1.01", "0.10,0.2,USD,0.02", "0,1,EUR,0.00", "2.5,101,JPY,253"})
    void arredondaApenasNoDestino(BigDecimal valor, BigDecimal taxa, String moeda, BigDecimal esperado) {
        assertEquals(esperado, ConversorMoedas.calcular(valor, taxa, moeda));
    }

    @Test
    void aceitaDoisSeparadoresERecuperaMenu() {
        responder(200, RESPOSTA);
        menu("inválida\n0\n8\n1\n1,00\n1\n2.00\n7\n1\n1\n");
        assertTrue(saida.toString().contains("1.00 USD = 5.13 BRL"));
        assertTrue(saida.toString().contains("2.00 USD = 10.25 BRL"));
        assertTrue(erros.toString().contains("Opção inválida"));
        assertEquals(2, consultas.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "-1", "1,001", "NaN", "Infinity", "1e3", "1234567890123", "1.2,3"})
    void recusaAntesDaConsultaESaiNoFimDaEntrada(String valor) {
        responder(200, RESPOSTA);
        menu("1\n" + valor + "\n1\n");
        assertTrue(erros.toString().contains("Valor inválido"));
        assertEquals(0, consultas.get());
    }

    @ParameterizedTest
    @CsvSource({"401,Acesso", "403,Acesso", "429,Limite", "503,indisponível", "302,indisponível"})
    void falhaHttpSemExporDadosNemSeguirRedirecionamentos(int status, String mensagem) {
        responder(status, "conteúdo privado");
        menu("1\n10\n7\n");
        assertTrue(erros.toString().contains(mensagem));
        assertFalse(erros.toString().contains("privado"));
        assertFalse(erros.toString().contains("teste"));
        assertEquals(1, consultas.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "[]", "{", "{}", "{\"result\":\"error\"}",
            "{\"result\":\"success\",\"base_code\":\"USD\"}"})
    void rejeitaRespostasIncompletas(String corpo) {
        verificarRejeicao(corpo);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1e999999", "null", "true", "\"5\"", "[]"})
    void rejeitaTaxasInvalidas(String taxa) {
        verificarRejeicao(RESPOSTA.replace("5.125", taxa));
    }

    @Test
    void rejeitaBaseDiferente() {
        verificarRejeicao(RESPOSTA.replace("USD", "EUR"));
    }

    @Test
    void rejeitaTaxaAusente() {
        verificarRejeicao(RESPOSTA.replace("BRL", "JPY"));
    }

    @Test
    void limitaTamanho() {
        verificarRejeicao(RESPOSTA + " ".repeat(65536));
    }

    private void verificarRejeicao(String corpo) {
        responder(200, corpo);
        assertThrows(ConversorMoedas.FalhaConsulta.class,
                () -> servico.converterMoeda("USD", "BRL", BigDecimal.ONE));
    }

    @Test
    void limitaEsperaPorResposta() {
        servidor.createContext("/", troca -> {
            try (troca) {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        servidor.start();
        var curto = new ConversorMoedas(base, "teste", 100);
        assertThrows(SocketTimeoutException.class,
                () -> curto.converterMoeda("USD", "BRL", BigDecimal.ONE));
    }
}
