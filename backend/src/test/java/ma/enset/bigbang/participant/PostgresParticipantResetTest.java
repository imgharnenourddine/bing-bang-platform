package ma.enset.bigbang.participant;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.UUID;
import ma.enset.bigbang.notification.RealtimeEvents;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="F06_TEST_DB_URL",matches=".+")
class PostgresParticipantResetTest {
 @Test void resetDeletesLinkedRecordsOnlyAndRestartsSequence() throws Exception {
  String url=System.getenv("F06_TEST_DB_URL"),user=System.getenv("F06_TEST_DB_USER"),pass=System.getenv("F06_TEST_DB_PASSWORD");String schema="reset_"+UUID.randomUUID().toString().replace("-","");
  try(var connection=DriverManager.getConnection(url,user,pass);var statement=connection.createStatement()){
   statement.execute("CREATE SCHEMA "+schema);statement.execute("SET search_path TO "+schema);
   for(String file:new String[]{"V1__foundation.sql","V2__administrator_accounts.sql","V3__spring_session.sql","V4__participants.sql","V5__draw_engine.sql","V6__prize_wheel.sql","V7__quiz_foundation.sql","V8__quiz_question_timing.sql","V9__quiz_pause_and_attempt_history.sql","V10__quiz_interrupted_attempts.sql"})statement.execute(Files.readString(Path.of("../database/migrations/"+file)));
  }
  try {
   var ds=new DriverManagerDataSource(url+(url.contains("?")?"&":"?")+"currentSchema="+schema,user,pass);var jdbc=new JdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var realtime=mock(RealtimeEvents.class);var service=new ParticipantResetService(jdbc,realtime);
   UUID admin=UUID.randomUUID(),person=UUID.randomUUID(),quiz=UUID.randomUUID(),question=UUID.randomUUID(),option=UUID.randomUUID(),prize=UUID.randomUUID(),draw=UUID.randomUUID();
   jdbc.update("INSERT INTO administrator_accounts(id,username,password_hash) VALUES (?,?,?)",admin,"admin","hash");
   jdbc.update("INSERT INTO participants(id,first_name,last_name,created_at) VALUES (?,'Test','Person',now())",person);
   jdbc.update("INSERT INTO participant_registration_sessions(session_digest,participant_id) VALUES (?,?)","a".repeat(64),person);
   jdbc.update("INSERT INTO spring_session(primary_id,session_id,creation_time,last_access_time,max_inactive_interval,expiry_time,principal_name) VALUES (?,?,0,0,100,9999999999999,?),(?,?,0,0,100,9999999999999,'admin')",UUID.randomUUID().toString(),UUID.randomUUID().toString(),person.toString(),UUID.randomUUID().toString(),UUID.randomUUID().toString());
   jdbc.update("INSERT INTO quiz_sessions(id,title,status,created_at,updated_at) VALUES (?,'Quiz','DRAFT',now(),now())",quiz);
   jdbc.update("INSERT INTO quiz_questions(id,quiz_session_id,question_text,position,duration_seconds,points,created_at,updated_at) VALUES (?,?,'Q',1,30,100,now(),now())",question,quiz);
   jdbc.update("INSERT INTO quiz_options(id,question_id,option_text,position,correct) VALUES (?,?,'Yes',1,true)",option,question);
   jdbc.update("INSERT INTO quiz_answers(id,question_id,participant_id,selected_option_id,awarded_points) VALUES (?,?,?,?,100)",UUID.randomUUID(),question,person,option);
   jdbc.update("INSERT INTO prizes(id,name,category,base_weight,initial_stock,remaining_stock,enabled) VALUES (?,'Prize','STANDARD',1,5,4,true)",prize);
   jdbc.update("UPDATE wheel_configuration SET consecutive_standard_awards=3 WHERE id=1");
   jdbc.update("INSERT INTO draws(id,cycle_id,participant_id,selected_by,status) VALUES (?,1,?,?,'ACTIVE')",draw,person,admin);
   assertThrows(RuntimeException.class,()->tx.executeWithoutResult(status->service.reset(1)));
   jdbc.update("UPDATE draws SET status='COMPLETED',completed_at=now() WHERE id=?",draw);
   jdbc.update("INSERT INTO prize_awards(id,draw_id,participant_id,prize_id,awarded_by,prize_name_snapshot,prize_category_snapshot,base_weight_snapshot,effective_weight_snapshot,winning_probability_snapshot,progression_before,progression_after,participant_number_snapshot,segments_snapshot) VALUES (?,?,?,?,?,'Prize','STANDARD',1,1,1,2,3,1,'[]'::jsonb)",UUID.randomUUID(),draw,person,prize,admin);
   assertThrows(RuntimeException.class,()->tx.executeWithoutResult(status->service.reset(2)));
   jdbc.update("UPDATE quiz_sessions SET status='OPEN',opened_at=now() WHERE id=?",quiz);
   assertThrows(RuntimeException.class,()->tx.executeWithoutResult(status->service.reset(1)));
   jdbc.update("UPDATE quiz_sessions SET status='DRAFT',opened_at=NULL WHERE id=?",quiz);
   tx.executeWithoutResult(status->service.reset(1));
   for(String table:new String[]{"participants","participant_registration_sessions","quiz_answers","draws","prize_awards"})assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM "+table,Long.class),table);
   assertEquals(1L,jdbc.queryForObject("SELECT count(*) FROM spring_session WHERE principal_name='admin'",Long.class));
   assertEquals(4,jdbc.queryForObject("SELECT remaining_stock FROM prizes WHERE id=?",Integer.class,prize));
   assertEquals(3L,jdbc.queryForObject("SELECT consecutive_standard_awards FROM wheel_configuration WHERE id=1",Long.class));
   assertEquals(1,jdbc.queryForObject("SELECT nextval('participant_number_seq')",Integer.class));
   verify(realtime).participantsReset();
   // A concurrent registration holding the shared lock must complete before reset checks its count.
   try(var connection=ds.getConnection();var pool=java.util.concurrent.Executors.newSingleThreadExecutor()){
    connection.setAutoCommit(false);
    try(var lock=connection.prepareStatement("SELECT pg_advisory_xact_lock_shared(?)")){lock.setLong(1,ParticipantResetService.REGISTRATION_RESET_LOCK);lock.execute();}
    var started=new java.util.concurrent.CountDownLatch(1);
    var reset=pool.submit(()->{started.countDown();return tx.execute(status->{service.reset(0);return true;});});
    assertTrue(started.await(2,java.util.concurrent.TimeUnit.SECONDS));Thread.sleep(100);assertFalse(reset.isDone());
    try(var insert=connection.prepareStatement("INSERT INTO participants(id,first_name,last_name,created_at) VALUES (?,'New','Registration',now())")){insert.setObject(1,UUID.randomUUID());insert.executeUpdate();}
    connection.commit();assertThrows(java.util.concurrent.ExecutionException.class,()->reset.get(3,java.util.concurrent.TimeUnit.SECONDS));
    assertEquals(1L,jdbc.queryForObject("SELECT count(*) FROM participants",Long.class));
   }

  } finally {try(var connection=DriverManager.getConnection(url,user,pass);var statement=connection.createStatement()){statement.execute("DROP SCHEMA "+schema+" CASCADE");}}
 }
}
