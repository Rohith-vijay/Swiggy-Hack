package com.swiggy.gatewindows.windows;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/student-windows")
public class StudentGateWindowController {

    private final StudentGateWindowService service;

    public StudentGateWindowController(StudentGateWindowService service) {
        this.service = service;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return service.listWindows();
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable String id) {
        return service.getWindowDetail(id);
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody Map<String, Object> body) {
        String gateId = body.get("gateId") != null ? String.valueOf(body.get("gateId")) : "GATE-KL-MAIN";
        String windowId = body.get("windowId") != null ? String.valueOf(body.get("windowId")) : null;
        Integer startMinuteOffset = body.get("startMinuteOffset") instanceof Number n ? n.intValue() : null;
        String title = body.get("title") != null ? String.valueOf(body.get("title")) : null;
        String studentId = body.get("studentId") != null ? String.valueOf(body.get("studentId")) : "STU-ROHITH";
        String studentName = body.get("studentName") != null ? String.valueOf(body.get("studentName")) : "Rohith";
        return service.createWindow(gateId, windowId, startMinuteOffset, title, studentId, studentName);
    }

    @PostMapping("/{id}/join")
    public Map<String, Object> join(@PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        String studentId = body != null && body.get("studentId") != null ? String.valueOf(body.get("studentId")) : "STU-ROHITH";
        String studentName = body != null && body.get("studentName") != null ? String.valueOf(body.get("studentName")) : "Rohith";
        return service.joinWindow(id, studentId, studentName);
    }

    @GetMapping("/{id}/chat")
    public Map<String, Object> chat(@PathVariable String id) {
        return service.getChat(id);
    }

    @PostMapping("/{id}/chat")
    public Map<String, Object> sendChat(@PathVariable String id, @RequestBody Map<String, Object> body) {
        String studentId = body.get("studentId") != null ? String.valueOf(body.get("studentId")) : "STU-ROHITH";
        String studentName = body.get("studentName") != null ? String.valueOf(body.get("studentName")) : "Rohith";
        String text = body.get("text") != null ? String.valueOf(body.get("text")) : "";
        return service.postChat(id, studentId, studentName, text);
    }

    @ExceptionHandler({IllegalStateException.class, IllegalArgumentException.class})
    public ResponseEntity<Map<String, Object>> handleBadRequest(RuntimeException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage(), "message", ex.getMessage()));
    }
}
