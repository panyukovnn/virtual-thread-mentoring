package ru.panyukovnn.classicthreadmentoring.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

@RestController
public class LoaderExample {

    private final HttpClient httpClient = HttpClient.newBuilder().build();
    private final ExecutorService executorService = Executors.newCachedThreadPool();

    /**
     * Демонстрационный эндпоинт, который выполняет 5 параллельных HTTP запросов
     * с использованием КЛАССИЧЕСКИХ потоков и CompletableFuture
     */
    @GetMapping("/demo")
    public DemoResponse performDemo() {
        Instant startTime = Instant.now();
        
        System.out.println("🐌 Начинаем демонстрацию с классическими потоками в потоке: " + Thread.currentThread());

        // Создаем 5 параллельных HTTP запросов через CompletableFuture
        List<CompletableFuture<String>> futures = IntStream.range(1, 6)
                .mapToObj(i -> makeAsyncHttpRequest(i))
                .toList();

        // Ожидаем завершения всех запросов
        CompletableFuture<Void> allFutures = CompletableFuture.allOf(
                futures.toArray(new CompletableFuture[0])
        );

        /*
        // Если раскомментировать данный участок кода, то мы увидим, что:
        // - для классических потоков ничего не поменялось, т.к. ожидание происходит в момент когда еще ожидаем ответа от внешнего сервиса
        // - для виртуальных потоков произойдет серьезное падение производительности, поскольку они блокируют carrier поток в synchronized блоках (в Java 21)
        Object lock = new Object();
        synchronized (lock) {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        }
         */

        try {
            // Ждем завершения всех запросов
            allFutures.join();
            
            // Собираем результаты
            List<String> results = futures.stream()
                    .map(CompletableFuture::join)
                    .toList();

            Instant endTime = Instant.now();
            Duration totalTime = Duration.between(startTime, endTime);

            System.out.println("✅ Все запросы завершены за: " + totalTime.toMillis() + " мс (классические потоки)");

            return new DemoResponse(
                    "success",
                    totalTime.toMillis(),
                    results.size(),
                    results,
                    "Использованы КЛАССИЧЕСКИЕ потоки для Tomcat и CompletableFuture"
            );

        } catch (Exception e) {
            System.err.println("❌ Ошибка при выполнении запросов: " + e.getMessage());
            Instant endTime = Instant.now();
            Duration totalTime = Duration.between(startTime, endTime);
            
            return new DemoResponse(
                    "error",
                    totalTime.toMillis(),
                    0,
                    List.of("Error: " + e.getMessage()),
                    "Ошибка при выполнении демонстрации (классические потоки)"
            );
        }
    }

    /**
     * Выполняет асинхронный HTTP запрос с использованием КЛАССИЧЕСКИХ потоков
     */
    private CompletableFuture<String> makeAsyncHttpRequest(int requestNumber) {
        // ВАЖНО: Используем ForkJoinPool.commonPool() вместо виртуальных потоков
        return CompletableFuture.supplyAsync(() -> {
            System.out.println("📡 Запрос #" + requestNumber + " выполняется в КЛАССИЧЕСКОМ потоке: " + Thread.currentThread());
            
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:8888/delay/2"))
                        .timeout(Duration.ofSeconds(5))
                        .GET()
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                
                String result = "Запрос #" + requestNumber + " завершен (классический поток). Статус: " + response.statusCode();
                System.out.println("✅ " + result);
                return result;
                
            } catch (Exception e) {
                String error = "Запрос #" + requestNumber + " завершился с ошибкой (классический поток): " + e.getMessage();
                System.err.println("❌ " + error);
                return error;
            }
        }, executorService);
    }

    /**
     * DTO для ответа демонстрации
     */
    public record DemoResponse(
            String status,
            long executionTimeMs,
            int completedRequests,
            List<String> results,
            String description
    ) {}
}
