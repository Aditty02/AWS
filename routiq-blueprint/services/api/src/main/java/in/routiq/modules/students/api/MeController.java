package in.routiq.modules.students.api;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentProfileRecord;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated endpoints for resolving the current verified student profile and private preferences.
 */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final StudentAccountService studentAccountService;

    public MeController(StudentAccountService studentAccountService) {
        this.studentAccountService = studentAccountService;
    }

    @GetMapping
    public MeResponse getMe(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return MeResponse.from(studentAccountService.getMe(principal));
    }

    @PatchMapping("/profile")
    public MeResponse updateProfile(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @Valid @RequestBody UpdateProfileRequest request
    ) {
        return MeResponse.from(
            studentAccountService.updateProfile(
                principal,
                request.displayName(),
                request.avatarRef(),
                request.acceptTerms()
            )
        );
    }

    @GetMapping("/preferences")
    public PreferencesResponse getPreferences(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return PreferencesResponse.from(studentAccountService.getPreferences(principal));
    }

    @PutMapping("/preferences")
    public PreferencesResponse updatePreferences(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @Valid @RequestBody UpdatePreferencesRequest request
    ) {
        return PreferencesResponse.from(
            studentAccountService.updatePreferences(
                principal,
                request.genderOptional(),
                request.groupPreference(),
                request.preferredWheelerCount(),
                request.privacyFlagsJson()
            )
        );
    }

    /**
     * Profile update payload; {@code acceptTerms=true} records onboarding consent.
     */
    public record UpdateProfileRequest(
        @Size(min = 2, max = 120) String displayName,
        @Size(max = 512) String avatarRef,
        Boolean acceptTerms
    ) {
    }

    /**
     * Private preference payload (visible only to the account owner and server matching).
     */
    public record UpdatePreferencesRequest(
        @Size(max = 32) String genderOptional,
        @Size(max = 32) String groupPreference,
        @Min(2) @Max(8) Integer preferredWheelerCount,
        @Size(max = 2000) String privacyFlagsJson
    ) {
    }

    /**
     * Authenticated owner's student profile view.
     */
    public record MeResponse(
        UUID id,
        String universityEmail,
        String role,
        String status,
        Instant verifiedAt,
        Instant termsAcceptedAt,
        String displayName,
        String avatarRef,
        String groupPreference,
        Integer preferredWheelerCount
    ) {
        static MeResponse from(StudentAccountService.StudentMeView view) {
            return new MeResponse(
                view.student().id(),
                view.student().universityEmail(),
                view.student().role(),
                view.student().status(),
                view.student().verifiedAt(),
                view.student().termsAcceptedAt(),
                view.profile().displayName(),
                view.profile().avatarRef(),
                view.profile().groupPreference(),
                view.profile().preferredWheelerCount()
            );
        }
    }

    /**
     * Private matching preferences response for the authenticated student only.
     */
    public record PreferencesResponse(
        String genderOptional,
        String groupPreference,
        Integer preferredWheelerCount,
        String privacyFlagsJson
    ) {
        static PreferencesResponse from(StudentProfileRecord profile) {
            return new PreferencesResponse(
                profile.genderOptional(),
                profile.groupPreference(),
                profile.preferredWheelerCount(),
                profile.privacyFlagsJson()
            );
        }
    }
}
