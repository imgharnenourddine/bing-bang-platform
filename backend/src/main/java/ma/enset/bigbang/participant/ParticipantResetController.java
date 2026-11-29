package ma.enset.bigbang.participant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class ParticipantResetController {
    private final ParticipantResetService reset;
    public ParticipantResetController(ParticipantResetService reset) { this.reset=reset; }
    public record ResetRequest(@NotNull @PositiveOrZero Long expectedCount, @NotNull String confirmation) { }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<java.util.Map<String,Object>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(java.util.Map.of("status",error.getStatusCode().value(),"detail",error.getReason()==null?"Request could not be completed.":error.getReason()));
    }
    @PostMapping("/api/admin/participants/reset")
    public ResponseEntity<Void> reset(@Valid @RequestBody ResetRequest request) {
        if (!"RESET PARTICIPANTS".equals(request.confirmation())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Type RESET PARTICIPANTS to confirm.");
        reset.reset(request.expectedCount());
        return ResponseEntity.noContent().build();
    }
}
