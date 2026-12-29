package pl.piomin.service.blockchain;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCoinbase;
import org.web3j.protocol.core.methods.response.EthGetTransactionCount;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import pl.piomin.service.blockchain.service.BlockchainService;

import java.io.IOException;
import java.math.BigInteger;

@SpringBootApplication
public class BlockchainApp {

    private static final Logger LOGGER = LoggerFactory.getLogger(BlockchainService.class);

    private final Web3j web3j;

    public BlockchainApp(Web3j web3j) {
        this.web3j = web3j;
    }

    public static void main(String[] args) {
        SpringApplication.run(BlockchainApp.class, args);
    }

    @PostConstruct
    public void listen() {

        web3j.transactionFlowable().subscribe(tx -> {

            LOGGER.info("New tx: id={}, block={}, from={}, to={}, value={}", tx.getHash(), tx.getBlockHash(), tx.getFrom(), tx.getTo(), tx.getValue().intValue());

            try {

                EthCoinbase coinbase = web3j.ethCoinbase().send();
                // The nonce is the transaction's own position among the sender's transactions, counted from 0.
                // The account's current count is the same for all transactions received in one poll.
                long senderTxNumber = tx.getNonce().longValue() + 1;
                LOGGER.info("Sender's tx number: {}", senderTxNumber);

                // Skip the coinbase's own transactions, otherwise a mined bonus could trigger further bonuses
                if (!tx.getFrom().equalsIgnoreCase(coinbase.getAddress())
                        && senderTxNumber % 10 == 0) {

                    EthGetTransactionCount tc = web3j.ethGetTransactionCount(coinbase.getAddress(), DefaultBlockParameterName.PENDING).send();
                    BigInteger gasPrice = web3j.ethGasPrice().send().getGasPrice();
                    Transaction transaction = Transaction.createEtherTransaction(coinbase.getAddress(), tc.getTransactionCount(), gasPrice, BigInteger.valueOf(21_000), tx.getFrom(), tx.getValue());
                    EthSendTransaction response = web3j.ethSendTransaction(transaction).send();
                    if (response.hasError()) {
                        LOGGER.warn("Tx rejected: {}", response.getError().getMessage());
                    }

                }

            } catch (IOException e) {
                LOGGER.error("Error getting transactions", e);
            }

        });

        LOGGER.info("Subscribed");

    }

}
