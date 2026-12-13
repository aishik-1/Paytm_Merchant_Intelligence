package com.example.merchantintelligence.config;
import com.example.merchantintelligence.model.Transaction;
import com.example.merchantintelligence.repository.TransactionRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
@Configuration
public class DemoDataLoader {
  @Bean CommandLineRunner seed(TransactionRepository repo){return args->{
    if(repo.count()>0)return;
    Random r=new Random(42); String[] methods={"UPI","CARD","WALLET"};
    String[] statuses={"SUCCESS","SUCCESS","SUCCESS","SUCCESS","FAILED","PENDING"};
    for(int i=1;i<=55;i++){
      LocalDateTime time=LocalDateTime.now().minusDays(r.nextInt(14)).withHour(9+r.nextInt(10)).withMinute(r.nextInt(60)).withSecond(0).withNano(0);
      repo.save(new Transaction("DEMO-"+String.format("%04d",i),"Customer "+(char)('A'+r.nextInt(5)),
        methods[r.nextInt(3)],BigDecimal.valueOf(100+r.nextInt(4900)),statuses[r.nextInt(6)],time));
    }
  };}
}
