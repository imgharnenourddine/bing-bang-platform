package ma.enset.bigbang.participant;

import ma.enset.bigbang.auth.AdministratorRepository;
import ma.enset.bigbang.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers=ParticipantResetController.class)
@Import(SecurityConfig.class)
class ParticipantResetSecurityTest {
 @Autowired MockMvc mvc;
 @MockBean ParticipantResetService service;
 @MockBean ParticipantRepository participants;
 @MockBean AdministratorRepository administrators;
 @Test void resetRequiresAdminCsrfAndExplicitConfirmation() throws Exception {
  String valid="{\"expectedCount\":2,\"confirmation\":\"RESET PARTICIPANTS\"}";
  mvc.perform(post("/api/admin/participants/reset").with(user("p").roles("PARTICIPANT")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(valid)).andExpect(status().isForbidden());
  mvc.perform(post("/api/admin/participants/reset").with(user("a").roles("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(valid)).andExpect(status().isForbidden());
  mvc.perform(post("/api/admin/participants/reset").with(user("a").roles("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"expectedCount\":2,\"confirmation\":\"yes\"}")).andExpect(status().isBadRequest());
  verifyNoInteractions(service);
  mvc.perform(post("/api/admin/participants/reset").with(user("a").roles("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(valid)).andExpect(status().isNoContent());
  verify(service).reset(2);
 }
}
