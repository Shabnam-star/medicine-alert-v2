import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;
import java.util.function.Consumer;

public class AlertService {

    public enum AlertStatus {
        EXPIRED,
        NEAR_EXPIRY,
        SAFE
    }

    public static final int NEAR_EXPIRY_DAYS = 30;
    private Timer alertTimer;

    public AlertStatus evaluateStatus(Medicine medicine) {
        LocalDate today = LocalDate.now();
        long daysUntilExpiry = ChronoUnit.DAYS.between(today, medicine.getExpiryDate());

        if (daysUntilExpiry < 0) {
            return AlertStatus.EXPIRED;
        } else if (daysUntilExpiry <= NEAR_EXPIRY_DAYS) {
            return AlertStatus.NEAR_EXPIRY;
        } else {
            return AlertStatus.SAFE;
        }
    }

    public String getDetailedStatusMessage(Medicine medicine) {
        LocalDate today = LocalDate.now();
        long days = ChronoUnit.DAYS.between(today, medicine.getExpiryDate());
        AlertStatus status = evaluateStatus(medicine);

        switch (status) {
            case EXPIRED:
                return String.format("[EXPIRED] Expired %d day(s) ago", Math.abs(days));
            case NEAR_EXPIRY:
                return days == 0
                        ? "[NEAR EXPIRY] Expires TODAY!"
                        : String.format("[NEAR EXPIRY] Expires in %d day(s)", days);
            default:
                return String.format("[SAFE] Expires in %d day(s)", days);
        }
    }

    public int countByStatus(List<Medicine> medicines, AlertStatus targetStatus) {
        int count = 0;
        for (Medicine m : medicines) {
            if (evaluateStatus(m) == targetStatus) {
                count++;
            }
        }
        return count;
    }

    public String buildAlertReport(List<Medicine> medicines) {
        if (medicines.isEmpty()) {
            return "No medicines in inventory.";
        }

        List<Medicine> expired = new ArrayList<>();
        List<Medicine> nearExpiry = new ArrayList<>();
        List<Medicine> safe = new ArrayList<>();

        for (Medicine m : medicines) {
            switch (evaluateStatus(m)) {
                case EXPIRED:
                    expired.add(m);
                    break;
                case NEAR_EXPIRY:
                    nearExpiry.add(m);
                    break;
                case SAFE:
                    safe.add(m);
                    break;
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("EXPIRY ALERT REPORT (").append(LocalDate.now()).append(")\n");
        sb.append("==================================================\n\n");

        sb.append("EXPIRED MEDICINES (").append(expired.size()).append("):\n");
        if (expired.isEmpty())
            sb.append("  None.\n");
        for (Medicine m : expired) {
            sb.append("  • ").append(m.getName()).append(" (Batch: ").append(m.getBatchNo())
                    .append(") -> ").append(getDetailedStatusMessage(m)).append("\n");
        }

        sb.append("\nNEAR EXPIRY - Within ").append(NEAR_EXPIRY_DAYS).append(" Days (").append(nearExpiry.size())
                .append("):\n");
        if (nearExpiry.isEmpty())
            sb.append("  None.\n");
        for (Medicine m : nearExpiry) {
            sb.append("  • ").append(m.getName()).append(" (Batch: ").append(m.getBatchNo())
                    .append(") -> ").append(getDetailedStatusMessage(m)).append("\n");
        }

        sb.append("\nSAFE MEDICINES (").append(safe.size()).append("):\n");
        if (safe.isEmpty())
            sb.append("  None.\n");
        for (Medicine m : safe) {
            sb.append("  • ").append(m.getName()).append(" (Batch: ").append(m.getBatchNo())
                    .append(") -> ").append(getDetailedStatusMessage(m)).append("\n");
        }

        return sb.toString();
    }

    public void startBackgroundMonitor(MedicineService medicineService, long intervalMillis,
            Consumer<String> onAlertUpdate) {
        stopBackgroundMonitor();
        alertTimer = new Timer("ExpiryAlertMonitor", true);
        alertTimer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                List<Medicine> currentMeds = medicineService.getAllMedicines();
                int expiredCount = countByStatus(currentMeds, AlertStatus.EXPIRED);
                int nearExpiryCount = countByStatus(currentMeds, AlertStatus.NEAR_EXPIRY);

                String summary = String.format("Total: %d  |  Expired: %d  |  Near Expiry (≤30d): %d",
                        currentMeds.size(), expiredCount, nearExpiryCount);
                if (onAlertUpdate != null) {
                    onAlertUpdate.accept(summary);
                }
            }
        }, 0, intervalMillis);
    }

    public void stopBackgroundMonitor() {
        if (alertTimer != null) {
            alertTimer.cancel();
            alertTimer = null;
        }
    }
}