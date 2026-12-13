package in.routiq.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.routiq.config.StompAuthChannelInterceptor;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.auth.domain.TokenVerifier;
import in.routiq.modules.rides.infrastructure.RideGroupRepository;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class StompAuthChannelInterceptorTest {

    private TokenVerifier tokenVerifier;
    private StudentAccountService studentAccountService;
    private RideGroupRepository rideGroupRepository;
    private StompAuthChannelInterceptor interceptor;
    private MessageChannel channel;

    @BeforeEach
    void setUp() {
        tokenVerifier = mock(TokenVerifier.class);
        studentAccountService = mock(StudentAccountService.class);
        rideGroupRepository = mock(RideGroupRepository.class);
        interceptor = new StompAuthChannelInterceptor(tokenVerifier, studentAccountService, rideGroupRepository);
        channel = mock(MessageChannel.class);
    }

    @Test
    void rejectsConnectWithoutValidBearerToken() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(msg, channel))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void enforcesGroupMembershipOnGroupTopicSubscribe() {
        UUID groupId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        var principal = new AuthenticatedStudent("uid-1", "s1@kiit.ac.in", Set.of("STUDENT"));
        when(studentAccountService.requireActiveStudent(principal))
            .thenReturn(new StudentRecord(studentId, "uid-1", "s1@kiit.ac.in", "STUDENT", "ACTIVE", Instant.now(), Instant.now()));
        when(rideGroupRepository.isActiveMember(groupId, studentId)).thenReturn(false).thenReturn(true);

        StompHeaderAccessor deniedAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        deniedAccessor.setDestination("/topic/groups/" + groupId);
        deniedAccessor.setUser(new UsernamePasswordAuthenticationToken(principal, null));
        Message<byte[]> deniedMsg = MessageBuilder.createMessage(new byte[0], deniedAccessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(deniedMsg, channel))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("NOT_GROUP_MEMBER");

        StompHeaderAccessor allowedAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        allowedAccessor.setDestination("/topic/groups/" + groupId);
        allowedAccessor.setUser(new UsernamePasswordAuthenticationToken(principal, null));
        Message<byte[]> allowedMsg = MessageBuilder.createMessage(new byte[0], allowedAccessor.getMessageHeaders());

        assertThat(interceptor.preSend(allowedMsg, channel)).isNotNull();
    }
}
