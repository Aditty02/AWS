package in.routiq.modules.students.domain;

/**
 * Student profile and private matching preferences (never exposed publicly to other users).
 */
public record StudentProfileRecord(
    String displayName,
    String avatarRef,
    String genderOptional,
    String groupPreference,
    Integer preferredWheelerCount,
    String privacyFlagsJson
) {
    public StudentProfileRecord(
        String displayName,
        String avatarRef,
        String genderOptional,
        String groupPreference,
        String privacyFlagsJson
    ) {
        this(displayName, avatarRef, genderOptional, groupPreference, null, privacyFlagsJson);
    }
}
