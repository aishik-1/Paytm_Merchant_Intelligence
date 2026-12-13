package com.example.merchantintelligence.controller;
import com.example.merchantintelligence.service.MerchantService;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController @RequestMapping("/api") @CrossOrigin(origins="${app.cors.allowed-origin}")
public class ApiController {
  private final MerchantService service;
  public ApiController(MerchantService service){this.service=service;}
  @GetMapping("/health") public Map<String,String> health(){return Map.of("status","UP");}
  @GetMapping("/dashboard") public Map<String,Object> dashboard(){return service.dashboard();}
  @GetMapping("/transactions") public Object transactions(@RequestParam(required=false) String status){return service.transactions(status);}
  @GetMapping("/analytics/daily") public Object daily(){return service.daily();}
  @GetMapping("/insights") public Object insights(){return service.insights();}
  @PostMapping("/assistant") public Map<String,String> assistant(@RequestBody Map<String,String> body){
    String q=body.getOrDefault("question","").trim();
    if(q.isBlank()||q.length()>500) throw new IllegalArgumentException("Question must contain 1–500 characters.");
    return Map.of("answer",service.answer(q),"mode","RULE_BASED_BASELINE",
      "disclaimer","Synthetic demo data; not a live Paytm service or an LLM.");
  }
}
