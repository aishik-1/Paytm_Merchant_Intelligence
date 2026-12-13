package com.example.merchantintelligence.repository;
import com.example.merchantintelligence.model.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface TransactionRepository extends JpaRepository<Transaction,Long> {
  List<Transaction> findAllByOrderByTransactionTimeDesc();
  List<Transaction> findByStatusIgnoreCaseOrderByTransactionTimeDesc(String status);
}
