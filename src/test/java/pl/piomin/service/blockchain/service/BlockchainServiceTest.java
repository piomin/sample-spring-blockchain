package pl.piomin.service.blockchain.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.Response;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import pl.piomin.service.blockchain.model.BlockchainTransaction;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BlockchainServiceTest {

    private final Web3j web3j = mock(Web3j.class, RETURNS_DEEP_STUBS);
    private final BlockchainService service = new BlockchainService(web3j);
    private final EthSendTransaction response = new EthSendTransaction();

    @BeforeEach
    void setUp() throws Exception {
        when(web3j.ethAccounts().send().getAccounts()).thenReturn(List.of("0xa", "0xb", "0xc"));
        when(web3j.ethGetTransactionCount(any(), any()).send().getTransactionCount()).thenReturn(BigInteger.ZERO);
        when(web3j.ethGasPrice().send().getGasPrice()).thenReturn(BigInteger.valueOf(1_000_000_000));
        when(web3j.ethSendTransaction(any()).send()).thenReturn(response);
    }

    @Test
    void shouldUseNodeGasPriceInsteadOfValue() throws Exception {
        response.setResult("0x1");
        service.process(new BlockchainTransaction(1, 2, 3));

        ArgumentCaptor<Transaction> tx = ArgumentCaptor.forClass(Transaction.class);
        verify(web3j, atLeastOnce()).ethSendTransaction(tx.capture());
        assertEquals("0x3b9aca00", tx.getValue().getGasPrice());
        assertEquals("0x3", tx.getValue().getValue());
    }

    @Test
    void shouldFailCleanlyWhenNodeRejects() {
        response.setError(new Response.Error(-32000, "insufficient funds for gas * price + value"));
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.process(new BlockchainTransaction(1, 2, 3)));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, e.getStatusCode());
        assertTrue(e.getReason().contains("insufficient funds"));
    }
}
