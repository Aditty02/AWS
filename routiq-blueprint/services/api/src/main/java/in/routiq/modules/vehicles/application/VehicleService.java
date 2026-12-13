package in.routiq.modules.vehicles.application;

import in.routiq.common.DomainException;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import in.routiq.modules.vehicles.domain.VehicleRecord;
import in.routiq.modules.vehicles.infrastructure.VehicleRepository;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for registering and listing student vehicles with wheeler-count validation.
 */
@Service
public class VehicleService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
        "TWO_WHEELER", "THREE_WHEELER", "FOUR_WHEELER", "CAR", "OTHER"
    );

    private final StudentAccountService studentAccountService;
    private final VehicleRepository vehicleRepository;

    public VehicleService(StudentAccountService studentAccountService, VehicleRepository vehicleRepository) {
        this.studentAccountService = studentAccountService;
        this.vehicleRepository = vehicleRepository;
    }

    @Transactional(readOnly = true)
    public List<VehicleRecord> listMine(AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        return vehicleRepository.findActiveByOwner(student.id());
    }

    @Transactional
    public VehicleRecord register(
        AuthenticatedStudent principal,
        String vehicleType,
        String makeModel,
        String color,
        String registrationLast4,
        int seatCapacity
    ) {
        return register(principal, vehicleType, null, makeModel, color, registrationLast4, seatCapacity);
    }

    @Transactional
    public VehicleRecord register(
        AuthenticatedStudent principal,
        String vehicleType,
        Integer requestedWheelerCount,
        String makeModel,
        String color,
        String registrationLast4,
        int seatCapacity
    ) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        String normalizedType = vehicleType.trim().toUpperCase();
        if (!ALLOWED_TYPES.contains(normalizedType)) {
            throw new DomainException(
                "VALIDATION_FAILED",
                "vehicleType must be TWO_WHEELER, THREE_WHEELER, FOUR_WHEELER, CAR, or OTHER",
                HttpStatus.BAD_REQUEST
            );
        }

        int resolvedWheelers = switch (normalizedType) {
            case "TWO_WHEELER" -> 2;
            case "THREE_WHEELER" -> 3;
            case "CAR", "FOUR_WHEELER" -> 4;
            default -> requestedWheelerCount != null ? requestedWheelerCount : 4;
        };

        if (resolvedWheelers < 2 || resolvedWheelers > 8) {
            throw new DomainException("VALIDATION_FAILED", "wheelerCount must be between 2 and 8", HttpStatus.BAD_REQUEST);
        }
        if (resolvedWheelers == 2 && seatCapacity > 1) {
            throw new DomainException("VALIDATION_FAILED", "2-wheeler offers cannot exceed 1 passenger seat", HttpStatus.BAD_REQUEST);
        }
        if (resolvedWheelers == 3 && seatCapacity > 3) {
            throw new DomainException("VALIDATION_FAILED", "3-wheeler offers cannot exceed 3 passenger seats", HttpStatus.BAD_REQUEST);
        }

        String cleanMakeModel = (makeModel == null || makeModel.isBlank()) ? null : makeModel.trim();
        String cleanReg = (registrationLast4 == null || registrationLast4.isBlank()) ? null : registrationLast4.trim();

        return vehicleRepository.create(
            student.id(),
            normalizedType,
            resolvedWheelers,
            cleanMakeModel,
            color.trim(),
            cleanReg,
            seatCapacity
        );
    }
}
