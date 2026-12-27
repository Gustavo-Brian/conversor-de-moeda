package one.conversor;

import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Scanner;

public class PontoDeEntrada {
    private record Par(String origem, String destino) {}

    private static final List<Par> PARES = List.of(
            new Par("USD", "BRL"), new Par("BRL", "USD"),
            new Par("EUR", "USD"), new Par("USD", "EUR"),
            new Par("GBP", "JPY"), new Par("AUD", "BRL"));

    public static void main(String[] args) {
        String chave = System.getenv("EXCHANGE_RATE_API_KEY");
        if (chave == null || !chave.matches("[a-zA-Z0-9_-]{1,128}")) {
            System.err.println("Configure EXCHANGE_RATE_API_KEY com sua chave antes de iniciar.");
            System.exit(2);
        }
        executar(new Scanner(System.in), System.out, System.err, new ConversorMoedas(chave));
    }

    static void executar(Scanner entrada, PrintStream saida, PrintStream erros, ConversorMoedas servico) {
        while (true) {
            saida.println("\n=== Conversor de Moedas ===");
            for (int i = 0; i < PARES.size(); i++) {
                var par = PARES.get(i);
                saida.printf("%d. %s → %s%n", i + 1, par.origem(), par.destino());
            }
            saida.printf("%d. Sair%nEscolha uma opção: ", PARES.size() + 1);
            if (!entrada.hasNextLine()) {
                return;
            }
            String opcao = entrada.nextLine().strip();
            if (opcao.equals(String.valueOf(PARES.size() + 1))) {
                return;
            }
            if (!opcao.matches("[1-6]")) {
                erros.println("Opção inválida. Escolha de 1 a 7.");
                continue;
            }
            var par = PARES.get(Integer.parseInt(opcao) - 1);
            saida.print("Valor em " + par.origem() + " (ex. 10,50): ");
            if (!entrada.hasNextLine()) {
                return;
            }
            String texto = entrada.nextLine().strip();
            if (!texto.matches("[0-9]{1,12}([.,][0-9]{1,2})?")) {
                erros.println("Valor inválido. Use até 12 dígitos e duas casas decimais, sem sinal.");
                continue;
            }
            var valor = new BigDecimal(texto.replace(',', '.'));
            try {
                var resultado = servico.converterMoeda(par.origem(), par.destino(), valor);
                saida.printf("%s %s = %s %s%n", valor.toPlainString(), par.origem(),
                        resultado.toPlainString(), par.destino());
            } catch (SocketTimeoutException e) {
                erros.println("Tempo de espera esgotado. Tente novamente.");
            } catch (ConversorMoedas.FalhaConsulta e) {
                erros.println(e.getMessage());
            } catch (IOException e) {
                erros.println("Falha de comunicação. Verifique a conexão.");
            }
        }
    }
}
