package com.example.merchantintelligence.service;

import com.example.merchantintelligence.dto.TransactionResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Broadcasts real-time ingested/imported payment events to connected dashboard tabs via SSE.
 */
@Service
public class LivePaymentStreamService {

  private static final long STREAM_TIMEOUT_MS = 10 * 60 * 1000L;

  private final Map<String, List<SseEmitter>> emittersByMerchant = new ConcurrentHashMap<>();

  public SseEmitter subscribe(String merchantId) {
    SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
    List<SseEmitter> list = emittersByMerchant.computeIfAbsent(
        merchantId, k -> new CopyOnWriteArrayList<>());
    list.add(emitter);

    Runnable cleanup = () -> list.remove(emitter);
    emitter.onCompletion(cleanup);
    emitter.onTimeout(cleanup);
    emitter.onError(ex -> cleanup.run());

    try {
      emitter.send(SseEmitter.event().name("connected").data(Map.of("merchantId", merchantId)));
    } catch (IOException ex) {
      cleanup.run();
    }
    return emitter;
  }

  public void publishPayment(String merchantId, TransactionResponse tx) {
    List<SseEmitter> list = emittersByMerchant.get(merchantId);
    if (list == null || list.isEmpty()) {
      return;
    }
    for (SseEmitter emitter : list) {
      try {
        emitter.send(SseEmitter.event().name("payment").data(tx));
      } catch (IOException ex) {
        list.remove(emitter);
      }
    }
  }
}
