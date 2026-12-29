package pl.piomin.service.blockchain;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.WalletUtils;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.admin.Admin;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.Response;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.utils.Convert;
import pl.piomin.service.blockchain.model.BlockchainTransaction;

import java.io.IOException;
import java.math.BigInteger;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
public class BlockchainTest {

    private static final Logger LOGGER = LoggerFactory.getLogger(BlockchainTest.class);

    // Pinned: newer Geth releases no longer have the personal API and eth_coinbase
    @Container
    static final GenericContainer clientEthereum = new GenericContainer("ethereum/client-go:v1.13.15")
            .withCommand("--http", "--http.corsdomain=*", "--http.addr=0.0.0.0", "--http.api=eth,net,web3,personal",
                    "--rpc.enabledeprecatedpersonal", "--allow-insecure-unlock", "--dev")
            .withExposedPorts(8545);

    @DynamicPropertySource
    static void registerCeProperties(DynamicPropertyRegistry registry) {
        registry.add("web3j.client-address",
                () -> String.format("http://localhost:%d", clientEthereum.getFirstMappedPort()));
    }

    @Autowired
    Web3j web3j;

    @Autowired
    Admin admin;
    @Autowired
    TestRestTemplate restTemplate;

    @Test
    void shouldStart() {

    }

    @Test
    void shouldGenerateWalletFile() throws Exception {
        String file = WalletUtils.generateFullNewWalletFile("piot123", null);
        LOGGER.info("Generating wallet file: {}", file);

        Credentials c = WalletUtils.loadCredentials("piot123", file);
        assertTrue(WalletUtils.isValidAddress(c.getAddress()));
    }

    @Test
    void shouldCreateAndFundAccount() throws Exception {
        String account = createAccount("123456");
        assertTrue(accounts().contains(account));

        fundFromCoinbase(account, BigInteger.valueOf(1000));
        assertEquals(BigInteger.valueOf(1000), balanceOf(account));
    }

    @Test
    void shouldRunTransaction() throws Exception {
        String from = createAccount("123456");
        String to = createAccount("123457");
        // The sender pays for gas on top of the transferred value
        fundFromCoinbase(from, Convert.toWei("1", Convert.Unit.ETHER).toBigIntegerExact());
        assertTrue(checked(admin.personalUnlockAccount(from, "123456").send()).accountUnlocked());

        BlockchainTransaction request = new BlockchainTransaction(accounts().indexOf(from), accounts().indexOf(to), 100);
        ResponseEntity<BlockchainTransaction> response = restTemplate.postForEntity("/transaction", request, BlockchainTransaction.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        BlockchainTransaction trx = response.getBody();
        LOGGER.info("Trx: {}", trx);
        assertTrue(trx.isAccepted());
        assertMined(trx.getId());
        assertEquals(BigInteger.valueOf(100), balanceOf(to));
    }

    private String createAccount(String password) throws IOException {
        // personal_newAccount returns a checksummed address, eth_accounts a lowercase one
        String account = checked(admin.personalNewAccount(password).send()).getAccountId().toLowerCase();
        LOGGER.info("Account created: {}", account);
        return account;
    }

    private void fundFromCoinbase(String to, BigInteger value) throws Exception {
        String coinbase = checked(web3j.ethCoinbase().send()).getAddress();
        BigInteger nonce = checked(web3j.ethGetTransactionCount(coinbase, DefaultBlockParameterName.PENDING).send()).getTransactionCount();
        BigInteger gasPrice = checked(web3j.ethGasPrice().send()).getGasPrice();
        Transaction transaction = Transaction.createEtherTransaction(coinbase, nonce, gasPrice, BigInteger.valueOf(21_000), to, value);
        assertMined(checked(web3j.ethSendTransaction(transaction).send()).getTransactionHash());
    }

    private void assertMined(String txHash) {
        // Right after startup Geth may answer with a "transaction indexing is in progress" error, so keep polling
        TransactionReceipt receipt = await().atMost(Duration.ofSeconds(20))
                .until(() -> web3j.ethGetTransactionReceipt(txHash).send().getTransactionReceipt(), Optional::isPresent)
                .orElseThrow();
        assertTrue(receipt.isStatusOK());
    }

    private List<String> accounts() throws IOException {
        return checked(web3j.ethAccounts().send()).getAccounts();
    }

    private BigInteger balanceOf(String account) throws IOException {
        return checked(web3j.ethGetBalance(account, DefaultBlockParameterName.LATEST).send()).getBalance();
    }

    // Web3j returns RPC errors in the response instead of throwing them
    private static <T extends Response<?>> T checked(T response) {
        assertFalse(response.hasError(), () -> "RPC error: " + response.getError().getMessage());
        return response;
    }
}
