package ma.enset.bigbang.participant;

import ma.enset.bigbang.notification.EventType;
import ma.enset.bigbang.notification.RealtimeEvents;
import ma.enset.bigbang.notification.RealtimePayload;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ParticipantResetService {
    // Shared with registration so the transactional sequence restart cannot race nextval().
    static final long REGISTRATION_RESET_LOCK = 612047222L;
    private final JdbcTemplate jdbc;
    private final RealtimeEvents realtime;
    public ParticipantResetService(JdbcTemplate jdbc, RealtimeEvents realtime) { this.jdbc=jdbc; this.realtime=realtime; }

    @Transactional
    public void reset(long expectedCount) {
        jdbc.queryForList("SELECT pg_advisory_xact_lock(?)", REGISTRATION_RESET_LOCK);
        jdbc.queryForObject("SELECT id FROM draw_control WHERE id=1 FOR UPDATE", Integer.class);
        // Serialize against quiz creation and lifecycle changes, including creation of a new current attempt.
        jdbc.queryForList("SELECT pg_advisory_xact_lock(?)", 612047221L);
        var states=jdbc.query("SELECT status FROM quiz_sessions WHERE archived_at IS NULL FOR UPDATE",(rs,n)->rs.getString(1));
        if(states.stream().anyMatch(s->!s.equals("DRAFT")&&!s.equals("FINISHED")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Reset or finish the active quiz first.");
        Boolean active=jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM draws WHERE status='ACTIVE')",Boolean.class);
        if(Boolean.TRUE.equals(active))throw new ResponseStatusException(HttpStatus.CONFLICT,"Resolve the active draw first.");
        Long count=jdbc.queryForObject("SELECT count(*) FROM participants",Long.class);
        if(count==null||count!=expectedCount)throw new ResponseStatusException(HttpStatus.CONFLICT,"Participant count changed. Refresh and try again.");
        // Invalidate only participant sessions. ADMIN sessions and prize stock/progression are retained.
        jdbc.update("DELETE FROM spring_session WHERE principal_name IN (SELECT id::text FROM participants) AND principal_name NOT IN (SELECT username FROM administrator_accounts)");
        jdbc.update("DELETE FROM quiz_answers");
        jdbc.update("DELETE FROM prize_awards");
        jdbc.update("DELETE FROM draws");
        jdbc.update("DELETE FROM participant_registration_sessions");
        jdbc.update("DELETE FROM participants");
        jdbc.execute("ALTER SEQUENCE participant_number_seq RESTART WITH 1");
        int cycle=jdbc.queryForObject("SELECT cycle_number FROM draw_cycles WHERE closed_at IS NULL",Integer.class);
        realtime.participantsReset();
        realtime.drawUpdate(EventType.DRAW_STATE_UPDATED,new RealtimePayload.DrawUpdate(null,cycle,null,null));
    }
}
