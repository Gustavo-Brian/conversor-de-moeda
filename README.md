# Currency converter · Conversor de Moedas

Convert one amount at a time from a Portuguese terminal menu. Rates are indicative, with no fees or spread.

## Project Background

Gustavo Brian built this Java exercise for Oracle Next Education (ONE), a program by Oracle and Alura. The December 2026 portfolio revision kept the six original currency pairs, added a Maven build and replaced floating-point calculations with decimal arithmetic. The tests use a local HTTP server to simulate exchange rates and service failures.

## Build and test

From the repository root, use JDK 17 and Maven 3.9 (also tested locally with
JDK 21 and Maven 3.9.12).

```sh
mvn clean verify
```

Maven downloads dependencies on the first build. Tests use a loopback HTTP
server with synthetic data. They need no key or provider access. Once cached,
repeat with `mvn -o clean verify`. Keep `target/lib/` beside the generated JAR.

## Run

For live conversions, obtain your own [ExchangeRate-API key](https://www.exchangerate-api.com/docs/authentication).
Set **EXCHANGE_RATE_API_KEY** at launch. This required string has no default.
For example, in Bash use a hidden prompt in a subshell to avoid shell history.

```bash
(
  read -rsp 'API key: ' EXCHANGE_RATE_API_KEY
  echo
  export EXCHANGE_RATE_API_KEY
  java -jar target/conversor.jar
)
```

Choose 1 USD → BRL, 2 BRL → USD, 3 EUR → USD, 4 USD → EUR,
5 GBP → JPY or 6 AUD → BRL. Enter a nonnegative amount with up to
12 integer digits and two optional decimals. Use a dot or comma without
grouping. For example, option 1 and `1,00` with a **simulated** rate of
5.125 produce `1.00 USD = 5.13 BRL`. Only the product is rounded
(half up, zero decimals for JPY and two for the other targets).

Each valid conversion requests the [latest base rates](https://www.exchangerate-api.com/docs/standard-requests)
over HTTPS using a bearer header. The amount stays local. The provider's
quota and update schedule apply. There are no automatic retries. Connect
and read timeouts are eight seconds each. Responses over 64 KiB, invalid
rates and mismatched base currencies are rejected.

Choose **7** or end input to exit normally (0). Missing or malformed
configuration exits with 2. Invalid input, rejected requests and network
failures write a diagnostic to standard error and return to the menu.
To try the menu without a real key or any API call, exit immediately.

```sh
printf '7\n' | EXCHANGE_RATE_API_KEY=unused java -jar target/conversor.jar
```
