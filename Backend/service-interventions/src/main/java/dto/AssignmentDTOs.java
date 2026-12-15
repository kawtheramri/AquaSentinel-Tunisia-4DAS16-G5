package dto;

public final class AssignmentDTOs {
    private AssignmentDTOs() {}
    public record Technician(Long id, String firstName, String lastName, String status, String level, Profile technicianProfile) {
        public record Profile(String speciality) {}
        public String fullName() { return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim(); }
        public String speciality() { return technicianProfile == null ? null : technicianProfile.speciality(); }
    }
    public record AssignmentResult(Long requestId, Long technicianId, String technicianName, String status) {}
    public record TechnicianPage(java.util.List<Technician> content) {}
}
