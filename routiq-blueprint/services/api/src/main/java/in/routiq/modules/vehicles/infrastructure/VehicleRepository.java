package in.routiq.modules.vehicles.infrastructure;

import in.routiq.modules.vehicles.domain.VehicleRecord;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL repository for student vehicles.
 */
@Repository
public class VehicleRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public VehicleRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<VehicleRecord> findActiveByOwner(UUID ownerStudentId) {
        return jdbc.query(
            """
            SELECT id, owner_student_id, vehicle_type, wheeler_count, make_model, color, registration_last4,
                   verification_status, seat_capacity, active, created_at
            FROM vehicles
            WHERE owner_student_id = :ownerId AND active = TRUE
            ORDER BY created_at DESC
            """,
            new MapSqlParameterSource("ownerId", ownerStudentId),
            (rs, rowNum) -> mapRow(rs)
        );
    }

    public Optional<VehicleRecord> findByIdAndOwner(UUID vehicleId, UUID ownerStudentId) {
        var rows = jdbc.query(
            """
            SELECT id, owner_student_id, vehicle_type, wheeler_count, make_model, color, registration_last4,
                   verification_status, seat_capacity, active, created_at
            FROM vehicles
            WHERE id = :id AND owner_student_id = :ownerId AND active = TRUE
            """,
            new MapSqlParameterSource()
                .addValue("id", vehicleId)
                .addValue("ownerId", ownerStudentId),
            (rs, rowNum) -> mapRow(rs)
        );
        return rows.stream().findFirst();
    }

    public VehicleRecord create(
        UUID ownerStudentId,
        String vehicleType,
        int wheelerCount,
        String makeModel,
        String color,
        String registrationLast4,
        int seatCapacity
    ) {
        return jdbc.queryForObject(
            """
            INSERT INTO vehicles (
                owner_student_id, vehicle_type, wheeler_count, make_model, color,
                registration_last4, verification_status, seat_capacity, active
            )
            VALUES (:ownerId, :vehicleType, :wheelerCount, :makeModel, :color, :regLast4, 'UNVERIFIED', :seatCapacity, TRUE)
            RETURNING id, owner_student_id, vehicle_type, wheeler_count, make_model, color, registration_last4,
                      verification_status, seat_capacity, active, created_at
            """,
            new MapSqlParameterSource()
                .addValue("ownerId", ownerStudentId)
                .addValue("vehicleType", vehicleType)
                .addValue("wheelerCount", wheelerCount)
                .addValue("makeModel", makeModel)
                .addValue("color", color)
                .addValue("regLast4", registrationLast4)
                .addValue("seatCapacity", seatCapacity),
            (rs, rowNum) -> mapRow(rs)
        );
    }

    private VehicleRecord mapRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new VehicleRecord(
            UUID.fromString(rs.getString("id")),
            UUID.fromString(rs.getString("owner_student_id")),
            rs.getString("vehicle_type"),
            rs.getInt("wheeler_count"),
            rs.getString("make_model"),
            rs.getString("color"),
            rs.getString("registration_last4"),
            rs.getString("verification_status"),
            rs.getInt("seat_capacity"),
            rs.getBoolean("active"),
            rs.getTimestamp("created_at").toInstant()
        );
    }
}
