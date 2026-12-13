package com.example.merchantintelligence.service;
import com.example.merchantintelligence.model.Transaction;
import com.example.merchantintelligence.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import java.math.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
@Service
public class MerchantService {
  private final TransactionRepository repo;
  public MerchantService(TransactionRepository repo){this.repo=repo;}
  public List<Transaction> transactions(String status){
    return status==null||status.isBlank()?repo.findAllByOrderByTransactionTimeDesc():repo.findByStatusIgnoreCaseOrderByTransactionTimeDesc(status);
  }
  public Map<String,Object> dashboard(){
    List<Transaction> all=repo.findAll();
    List<Transaction> ok=all.stream().filter(t->t.getStatus().equals("SUCCESS")).toList();
    BigDecimal total=ok.stream().map(Transaction::getAmount).reduce(BigDecimal.ZERO,BigDecimal::add);
    long failed=all.stream().filter(t->t.getStatus().equals("FAILED")).count();
    Map<String,Object> m=new LinkedHashMap<>();
    m.put("totalTransactionValue",total); m.put("totalTransactions",all.size());
    m.put("successfulTransactions",ok.size()); m.put("failedTransactions",failed);
    m.put("successRate",all.isEmpty()?0:Math.round(ok.size()*1000.0/all.size())/10.0);
    return m;
  }
  public List<Map<String,Object>> daily(){
    Map<LocalDate,BigDecimal> grouped=repo.findAll().stream().filter(t->t.getStatus().equals("SUCCESS"))
      .collect(Collectors.groupingBy(t->t.getTransactionTime().toLocalDate(),TreeMap::new,
      Collectors.reducing(BigDecimal.ZERO,Transaction::getAmount,BigDecimal::add)));
    return grouped.entrySet().stream().map(e->Map.<String,Object>of("date",e.getKey(),"total",e.getValue())).toList();
  }
  public Map<String,Object> insights(){
    Map<String,BigDecimal> methods=repo.findAll().stream().filter(t->t.getStatus().equals("SUCCESS"))
      .collect(Collectors.groupingBy(Transaction::getPaymentMethod,Collectors.reducing(BigDecimal.ZERO,Transaction::getAmount,BigDecimal::add)));
    String top=methods.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("No data");
    return Map.of("topPaymentMethod",top,"paymentMethodTotals",methods,
      "message",methods.isEmpty()?"No successful transactions yet.":"Highest-value payment method in this demo data: "+top+".");
  }
  public String answer(String question){
    String q=question.toLowerCase(Locale.ROOT); Map<String,Object> d=dashboard();
    if(q.contains("fail")) return "There are "+d.get("failedTransactions")+" failed transactions in this demo dataset.";
    if(q.contains("success rate")) return "The transaction success rate is "+d.get("successRate")+"%.";
    if(q.contains("method")||q.contains("channel")||q.contains("upi")||q.contains("card"))
      return "The highest-value successful payment method is "+insights().get("topPaymentMethod")+".";
    if(q.contains("today")){
      LocalDate today=LocalDate.now();
      BigDecimal total=repo.findAll().stream().filter(t->t.getStatus().equals("SUCCESS")&&t.getTransactionTime().toLocalDate().equals(today))
        .map(Transaction::getAmount).reduce(BigDecimal.ZERO,BigDecimal::add);
      return "Successful payment value recorded today is "+money(total)+".";
    }
    if(q.contains("total")||q.contains("received")||q.contains("revenue"))
      return "Total successful transaction value in this demo dataset is "+money(new BigDecimal(d.get("totalTransactionValue").toString()))+".";
    return "Try asking about today's amount, total received, failed transactions, success rate or payment methods.";
  }
  private String money(BigDecimal n){return "₹"+n.setScale(2,RoundingMode.HALF_UP);}
}
