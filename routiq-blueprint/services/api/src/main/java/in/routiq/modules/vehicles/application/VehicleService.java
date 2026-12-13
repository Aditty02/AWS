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
 * Application service for registering and listing student vehicles.
 */
@Service
public class VehicleService {

    private static final Set<String> ALLOWED_TYPES = Set.of("CAR", "TWO_WHEELER");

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
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        String normalizedType = vehicleType.trim().toUpperCase();
        if (!ALLOWED_TYPES.contains(normalizedType)) {
            throw new DomainException("VALIDATION_FAILED", "vehicleType must be CAR or TWO_WHEELER", HttpStatus.BAD_REQUEST);
        }
        if ("TWO_WHEELER".equals(normalizedType) && seatCapacity > 1) {
            throw new DomainException("VALIDATION_FAILED", "TWO_WHEELER offers cannot exceed 1 passenger seat", HttpStatus.BAD_REQUEST);
        }
        String cleanMakeModel = (makeModel == null || makeModel.isBlank()) ? null : makeModel.trim();
        String cleanReg = (registrationLast4 == null || registrationLast4.isBlank()) ? null : registrationLast4.trim();

        return vehicleRepository.create(
            student.id(),
            normalizedType,
            cleanMakeModel,
            color.trim(),
            cleanReg,
            seatCapacity
        );
    }
}
