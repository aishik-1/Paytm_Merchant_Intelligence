package com.example.merchantintelligence.repository;

import com.example.merchantintelligence.model.Transaction;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * JPA repository for querying, filtering, and aggregating merchant transactions in MySQL.
 */
public interface TransactionRepository
    extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

  List<Transaction> findAllByOrderByTransactionTimeDesc();

  List<Transaction> findByStatusIgnoreCaseOrderByTransactionTimeDesc(String status);

  long countBySettlementStatusIsNull();

  long countByStatusIgnoreCase(String status);

  @Query("SELECT COALESCE(SUM(t.amount), 0) FROM Transaction t WHERE UPPER(t.status) = UPPER(:status)")
  BigDecimal sumAmountByStatus(@Param("status") String status);

  @Query("""
      SELECT COALESCE(SUM(t.amount), 0)
      FROM Transaction t
      WHERE UPPER(t.status) = UPPER(:status)
        AND t.transactionTime >= :start
        AND t.transactionTime < :end
      """)
  BigDecimal sumAmountByStatusAndTimeRange(
      @Param("status") String status,
      @Param("start") LocalDateTime start,
      @Param("end") LocalDateTime end);

  @Query("""
      SELECT COUNT(t)
      FROM Transaction t
      WHERE UPPER(t.status) = UPPER(:status)
        AND t.transactionTime >= :start
        AND t.transactionTime < :end
      """)
  long countByStatusAndTimeRange(
      @Param("status") String status,
      @Param("start") LocalDateTime start,
      @Param("end") LocalDateTime end);

  @Query("""
      SELECT t.paymentMethod, COALESCE(SUM(t.amount), 0), COUNT(t)
      FROM Transaction t
      WHERE UPPER(t.status) = 'SUCCESS'
      GROUP BY t.paymentMethod
      ORDER BY COALESCE(SUM(t.amount), 0) DESC
      """)
  List<Object[]> summarizeSuccessfulByPaymentMethod();

  @Query("""
      SELECT COALESCE(t.paymentChannel, t.paymentMethod), COALESCE(SUM(t.amount), 0), COUNT(t)
      FROM Transaction t
      WHERE UPPER(t.status) = 'SUCCESS'
      GROUP BY COALESCE(t.paymentChannel, t.paymentMethod)
      ORDER BY COALESCE(SUM(t.amount), 0) DESC
      """)
  List<Object[]> summarizeSuccessfulByPaymentChannel();

  List<Transaction> findByStatusIgnoreCaseOrderByTransactionTimeAsc(String status);

  List<Transaction> findByTransactionTimeBetweenOrderByTransactionTimeAsc(
      LocalDateTime start, LocalDateTime end);
}
