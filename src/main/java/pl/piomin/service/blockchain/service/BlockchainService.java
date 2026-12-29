package pl.piomin.service.blockchain.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthGetTransactionReceipt;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import pl.piomin.service.blockchain.model.BlockchainTransaction;

import java.io.IOException;
import java.math.BigInteger;
import java.util.List;

@Service
public class BlockchainService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BlockchainService.class);

    private static final BigInteger GAS_LIMIT = BigInteger.valueOf(21_000);

    private final Web3j web3j;

    public BlockchainService(Web3j web3j) {
        this.web3j = web3j;
    }

    public BlockchainTransaction process(BlockchainTransaction trx) throws IOException {

        List<String> accounts = web3j.ethAccounts().send().getAccounts();
        String from = accountAt(accounts, trx.getFromId());
        String to = accountAt(accounts, trx.getToId());
        BigInteger value = BigInteger.valueOf(trx.getValue());

        BigInteger nonce = web3j.ethGetTransactionCount(from, DefaultBlockParameterName.PENDING).send().getTransactionCount();
        BigInteger gasPrice = web3j.ethGasPrice().send().getGasPrice();

        Transaction transaction = Transaction.createEtherTransaction(from, nonce, gasPrice, GAS_LIMIT, to, value);

        EthSendTransaction response = web3j.ethSendTransaction(transaction).send();

        if (response.hasError()) {
            LOGGER.warn("Tx rejected: {}", response.getError().getMessage());
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, response.getError().getMessage());
        }

        trx.setAccepted(true);
        String txHash = response.getTransactionHash();
        LOGGER.info("Tx hash: {}", txHash);

        trx.setId(txHash);
        EthGetTransactionReceipt receipt = web3j.ethGetTransactionReceipt(txHash).send();

        receipt.getTransactionReceipt().ifPresent(transactionReceipt -> LOGGER.info("Tx receipt:  {}", transactionReceipt.getCumulativeGasUsed().intValue()));

        return trx;

    }

    private static String accountAt(List<String> accounts, int id) {
        if (id < 0 || id >= accounts.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown account index: " + id);
        }
        return accounts.get(id);
    }

}
