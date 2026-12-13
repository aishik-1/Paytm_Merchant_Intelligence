package com.example.merchantintelligence.model;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
@Entity @Table(name="transactions")
public class Transaction {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
  @Column(nullable=false, unique=true) private String referenceId;
  @Column(nullable=false) private String customerLabel;
  @Column(nullable=false) private String paymentMethod;
  @Column(nullable=false, precision=12, scale=2) private BigDecimal amount;
  @Column(nullable=false) private String status;
  @Column(nullable=false) private LocalDateTime transactionTime;
  public Transaction() {}
  public Transaction(String ref,String customer,String method,BigDecimal amount,String status,LocalDateTime time) {
    this.referenceId=ref; this.customerLabel=customer; this.paymentMethod=method;
    this.amount=amount; this.status=status; this.transactionTime=time;
  }
  public Long getId(){return id;} public String getReferenceId(){return referenceId;}
  public String getCustomerLabel(){return customerLabel;} public String getPaymentMethod(){return paymentMethod;}
  public BigDecimal getAmount(){return amount;} public String getStatus(){return status;}
  public LocalDateTime getTransactionTime(){return transactionTime;}
}
