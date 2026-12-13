package in.routiq.config;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.auth.domain.TokenVerifier;
import in.routiq.modules.rides.infrastructure.RideGroupRepository;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import java.security.Principal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * Enforces Bearer token authentication on STOMP CONNECT and server-side group membership
 * authorization on STOMP SUBSCRIBE frames.
 */
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String GROUP_TOPIC_PREFIX = "/topic/groups/";

    private final TokenVerifier tokenVerifier;
    private final StudentAccountService studentAccountService;
    private final RideGroupRepository rideGroupRepository;

    public StompAuthChannelInterceptor(
        TokenVerifier tokenVerifier,
        StudentAccountService studentAccountService,
        RideGroupRepository rideGroupRepository
    ) {
        this.tokenVerifier = tokenVerifier;
        this.studentAccountService = studentAccountService;
        this.rideGroupRepository = rideGroupRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String authHeader = accessor.getFirstNativeHeader("Authorization");
            if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
                throw new AccessDeniedException("Missing Bearer token on WebSocket CONNECT");
            }
            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            Optional<AuthenticatedStudent> verified = tokenVerifier.verify(token);
            if (verified.isEmpty()) {
                throw new AccessDeniedException("Invalid Bearer token on WebSocket CONNECT");
            }
            AuthenticatedStudent principal = verified.get();
            var authorities = principal.roles().stream()
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                .toList();
            accessor.setUser(new UsernamePasswordAuthenticationToken(principal, null, authorities));
            return message;
        }

        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            String destination = accessor.getDestination();
            AuthenticatedStudent principal = extractPrincipal(accessor.getUser());
            if (principal == null) {
                throw new AccessDeniedException("Unauthenticated WebSocket subscription");
            }
            if (destination == null) {
                throw new AccessDeniedException("Missing subscription destination");
            }
            if (destination.startsWith(GROUP_TOPIC_PREFIX)) {
                UUID groupId = parseGroupId(destination.substring(GROUP_TOPIC_PREFIX.length()));
                StudentRecord student = studentAccountService.requireActiveStudent(principal);
                if (!rideGroupRepository.isActiveMember(groupId, student.id())) {
                    throw new AccessDeniedException("NOT_GROUP_MEMBER");
                }
            } else if (!destination.startsWith("/user/queue/")) {
                throw new AccessDeniedException("Unsupported subscription topic");
            }
        }

        return message;
    }

    private AuthenticatedStudent extractPrincipal(Principal user) {
        if (user instanceof UsernamePasswordAuthenticationToken token
            && token.getPrincipal() instanceof AuthenticatedStudent student) {
            return student;
        }
        return null;
    }

    private UUID parseGroupId(String raw) {
        String idPart = raw.contains("/") ? raw.substring(0, raw.indexOf('/')) : raw;
        try {
            return UUID.fromString(idPart);
        } catch (IllegalArgumentException ex) {
            throw new AccessDeniedException("Invalid group identifier in subscription");
        }
    }
}
