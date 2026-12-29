## Introduction to Blockchain with Java using Ethereum, web3j and Spring Boot  [![Twitter](https://img.shields.io/twitter/follow/piotr_minkowski.svg?style=social&logo=twitter&label=Follow%20Me)](https://twitter.com/piotr_minkowski)

[![CircleCI](https://circleci.com/gh/piomin/sample-spring-blockchain.svg?style=svg)](https://circleci.com/gh/piomin/sample-spring-blockchain)

[![SonarCloud](https://sonarcloud.io/images/project_badges/sonarcloud-black.svg)](https://sonarcloud.io/dashboard?id=piomin_sample-spring-blockchain)
[![Bugs](https://sonarcloud.io/api/project_badges/measure?project=piomin_sample-spring-blockchain&metric=bugs)](https://sonarcloud.io/dashboard?id=piomin_sample-spring-blockchain)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=piomin_sample-spring-blockchain&metric=coverage)](https://sonarcloud.io/dashboard?id=piomin_sample-spring-blockchain)
[![Lines of Code](https://sonarcloud.io/api/project_badges/measure?project=piomin_sample-spring-blockchain&metric=ncloc)](https://sonarcloud.io/dashboard?id=piomin_sample-spring-blockchain)

> :warning: This repository contains examples of Spring Boot, Web3j, and Ethereum, but won't be updated anymore, since I'm not actively working with Web3j right now.

A small Spring Boot application that talks to an Ethereum node through [Web3j](https://github.com/hyperledger-web3j/web3j). It shows how to:

- configure a Web3j client in Spring Boot, over HTTP or IPC
- send ether between accounts managed by the node, using a REST endpoint
- listen for new transactions on the chain and react to them
- test the integration against a real Geth node with Testcontainers

The project accompanies the article [Introduction to Blockchain with Java using Ethereum, web3j and Spring Boot](https://piotrminkowski.com/2018/06/22/introduction-to-blockchain-with-java-using-ethereum-web3j-and-spring-boot/). The code has changed since the article was published, so follow this README for running it.

## How it works

**Sending a transaction.** `POST /transaction` takes the indexes of two accounts in the node's `eth_accounts` list and an amount in wei. `BlockchainService` reads the sender's nonce and the current gas price from the node, then submits the transfer. The node signs it, so the sender's account must be unlocked there.

**Listening for transactions.** On startup, `BlockchainApp` subscribes to new transactions and logs each one. If the sender's transaction count is divisible by 10 when the event is handled, the app sends the same amount back to the sender from the node's coinbase account as a bonus. Web3j polls the node for new blocks, so transactions sent in quick succession are handled together and all see the same count. A burst can therefore trigger several bonuses, or none.

## Tech stack

- Java 21 and Maven
- Spring Boot 3.5
- Web3j 5.0
- springdoc-openapi (Swagger UI)
- JUnit 5, Mockito and Testcontainers

## Getting started

You need JDK 21, Maven and Docker.

### 1. Start an Ethereum node

Run Geth in developer mode:

```shell
docker run -d --name geth -p 127.0.0.1:8545:8545 ethereum/client-go:v1.13.15 \
  --dev --http --http.addr=0.0.0.0 \
  --rpc.enabledeprecatedpersonal --allow-insecure-unlock
```

The version is pinned on purpose. Recent Geth releases removed the `personal` API, used below to create accounts, and the `eth_coinbase` method, used by the bonus logic. These flags are for local development only.

### 2. Create test accounts

Developer mode starts with one funded, unlocked account at index 0. Add two more:

```shell
docker exec geth geth attach --exec 'personal.newAccount("test")' /tmp/geth.ipc
docker exec geth geth attach --exec 'personal.newAccount("test")' /tmp/geth.ipc
```

### 3. Run the application

```shell
mvn spring-boot:run
```

The application listens on port 8090. Swagger UI is available at http://localhost:8090/swagger-ui.html.

### 4. Send a transaction

Transfer 1 ETH (10^18 wei) from account 0 to account 1:

```shell
curl http://localhost:8090/transaction \
  -H 'Content-Type: application/json' \
  -d '{"fromId": 0, "toId": 1, "value": 1000000000000000000}'
```

```json
{
  "id": "0xb3602c0b17881dd6e79b0fc7ee61bc859b3d38546055af424622ceca4c418882",
  "fromId": 0,
  "toId": 1,
  "value": 1000000000000000000,
  "accepted": true
}
```

`id` is the transaction hash. `accepted` means the node accepted the transaction, not that it has already been mined.

To send from another account, fund it as above and unlock it first:

```shell
docker exec geth geth attach --exec 'personal.unlockAccount(eth.accounts[1], "test", 0)' /tmp/geth.ipc
```

When you are done, remove the node with `docker rm -f geth`.

## Error responses

Errors are returned as [problem details](https://www.rfc-editor.org/rfc/rfc9457), with the reason in the `detail` field.

| Status | Cause |
|--------|-------|
| `400 Bad Request` | There is no account at the given index |
| `422 Unprocessable Entity` | The node rejected the transaction, for example because the account is locked or has insufficient funds |

## Configuration

Set these in `src/main/resources/application.yml`, or override them the usual Spring Boot way.

| Property | Value in this project | Description |
|----------|---------|-------------|
| `server.port` | `8090` | HTTP port; also set by the `PORT` environment variable |
| `web3j.client-address` | `http://localhost:8545` | Node address: an HTTP URL or the path to an IPC socket |
| `web3j.admin-client` | `true` | Also creates a Web3j `Admin` client, used by the tests to create accounts |
| `web3j.http-timeout-seconds` | not set | Connect, read and write timeout for HTTP connections |

## Running the tests

```shell
mvn test
```

Docker must be running, because `BlockchainTest` starts its own Geth container. It also writes a `UTC--*.json` wallet file to the project directory, which you can delete. To run only the unit tests, which don't need Docker:

```shell
mvn test -Dtest=BlockchainServiceTest
```
