package com.example.merchantintelligence.service;

import com.example.merchantintelligence.model.GatewayConnection;
import com.example.merchantintelligence.model.Transaction;
import java.util.List;

/**
 * Contract for syncing transactions from a merchant payment gateway or sandbox adapter.
 */
public interface PaymentGatewayClient {

  String providerCode();

  List<Transaction> fetchTransactions(GatewayConnection connection, String decryptedSecret);
}
