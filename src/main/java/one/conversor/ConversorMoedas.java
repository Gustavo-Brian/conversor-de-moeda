package one.conversor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Currency;

final class ConversorMoedas {
    static final class FalhaConsulta extends IOException {
        private static final long serialVersionUID = 1L;

        FalhaConsulta(String mensagem) {
            super(mensagem);
        }

        FalhaConsulta(String mensagem, Exception causa) {
            super(mensagem, causa);
        }
    }

    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final int LIMITE = 64 * 1024;
    private final URI base;
    private final String chave;
    private final int timeoutMs;

    ConversorMoedas(String chave) {
        this(URI.create("https://v6.exchangerate-api.com/v6/latest/"), chave, 8000);
    }

    ConversorMoedas(URI base, String chave, int timeoutMs) {
        this.base = base;
        this.chave = chave;
        this.timeoutMs = timeoutMs;
    }

    static BigDecimal calcular(BigDecimal valor, BigDecimal taxa, String destino) {
        int casas = Currency.getInstance(destino).getDefaultFractionDigits();
        return valor.multiply(taxa).setScale(casas, RoundingMode.HALF_UP);
    }

    BigDecimal converterMoeda(String origem, String destino, BigDecimal valor) throws IOException {
        var conexao = (HttpURLConnection) base.resolve(origem).toURL().openConnection();
        try {
            conexao.setConnectTimeout(timeoutMs);
            conexao.setReadTimeout(timeoutMs);
            conexao.setInstanceFollowRedirects(false);
            conexao.setRequestProperty("Authorization", "Bearer " + chave);
            int status = conexao.getResponseCode();
            if (status != 200) {
                throw new FalhaConsulta(switch (status) {
                    case 401, 403 -> "Acesso recusado. Confira sua chave.";
                    case 429 -> "Limite de consultas atingido. Tente mais tarde.";
                    default -> "Serviço indisponível (HTTP " + status + "). Tente mais tarde.";
                });
            }
            try (var entrada = conexao.getInputStream()) {
                byte[] dados = entrada.readNBytes(LIMITE + 1);
                if (dados.length > LIMITE) {
                    throw new FalhaConsulta("Resposta muito grande. Tente mais tarde.");
                }
                var taxa = lerTaxa(new String(dados, StandardCharsets.UTF_8), origem, destino);
                return calcular(valor, taxa, destino);
            }
        } finally {
            conexao.disconnect();
        }
    }

    private static BigDecimal lerTaxa(String corpo, String origem, String destino) throws IOException {
        try {
            var resposta = JSON.fromJson(corpo, JsonObject.class);
            if (resposta == null || !JSON.toJsonTree("success").equals(resposta.get("result"))) {
                throw new FalhaConsulta("Consulta recusada. Confira sua chave e o limite de consultas.");
            }
            var taxas = resposta.get("conversion_rates");
            if (!JSON.toJsonTree(origem).equals(resposta.get("base_code"))
                    || taxas == null || !taxas.isJsonObject()) {
                throw new FalhaConsulta("Resposta inválida. Tente mais tarde.");
            }
            var item = taxas.getAsJsonObject().get(destino);
            if (item != null && item.isJsonPrimitive() && item.getAsJsonPrimitive().isNumber()) {
                var taxa = item.getAsBigDecimal();
                if (taxa.signum() > 0 && taxa.precision() <= 32 && Math.abs((long) taxa.scale()) <= 32) {
                    return taxa;
                }
            }
            throw new FalhaConsulta("Taxa ausente ou inválida. Tente mais tarde.");
        } catch (JsonParseException | NumberFormatException e) {
            throw new FalhaConsulta("Resposta inválida. Tente mais tarde.", e);
        }
    }
}
