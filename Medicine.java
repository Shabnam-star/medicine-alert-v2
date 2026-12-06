import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public class Medicine {
    private String name;
    private String batchNo;
    private int quantity;
    private LocalDate manufactureDate;
    private LocalDate expiryDate;
    private String purpose;

    public static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public Medicine(String name, String batchNo, int quantity, LocalDate manufactureDate, LocalDate expiryDate) {
        this(name, batchNo, quantity, manufactureDate, expiryDate, null);
    }

    public Medicine(String name, String batchNo, int quantity, LocalDate manufactureDate, LocalDate expiryDate,
            String purpose) {
        if (name == null || name.trim().isEmpty())
            throw new IllegalArgumentException("Medicine name cannot be empty.");
        if (batchNo == null || batchNo.trim().isEmpty())
            throw new IllegalArgumentException("Batch number cannot be empty.");
        if (quantity < 0)
            throw new IllegalArgumentException("Quantity cannot be negative.");
        if (manufactureDate == null || expiryDate == null)
            throw new IllegalArgumentException("Dates cannot be null.");
        if (!expiryDate.isAfter(manufactureDate))
            throw new IllegalArgumentException("Expiry date must be after manufacture date.");

        this.name = name.trim();
        this.batchNo = batchNo.trim();
        this.quantity = quantity;
        this.manufactureDate = manufactureDate;
        this.expiryDate = expiryDate;
        this.purpose = (purpose == null || purpose.trim().isEmpty()) ? detectPurpose(this.name) : purpose.trim();
    }

    public static String detectPurpose(String medicineName) {
        if (medicineName == null || medicineName.trim().isEmpty())
            return "General medication";
        String n = medicineName.toLowerCase();
        if (n.contains("paracetamol") || n.contains("dolo") || n.contains("crocin") || n.contains("calpol"))
            return "Fever & mild-to-moderate pain relief";
        if (n.contains("amoxicillin") || n.contains("augmentin") || n.contains("azith") || n.contains("cefixime")
                || n.contains("cipro"))
            return "Antibiotic — treats bacterial infections";
        if (n.contains("ibuprofen") || n.contains("combiflam") || n.contains("diclofenac") || n.contains("aceclofenac"))
            return "Pain, swelling & inflammation relief";
        if (n.contains("cetirizine") || n.contains("allegra") || n.contains("levocet") || n.contains("loratadine"))
            return "Allergy, cold, sneezing & itching relief";
        if (n.contains("pantoprazole") || n.contains("omeprazole") || n.contains("pan-d") || n.contains("rantac")
                || n.contains("gelusil"))
            return "Acidity, heartburn & stomach ulcer relief";
        if (n.contains("metformin") || n.contains("glimepiride") || n.contains("glycomet"))
            return "Diabetes — controls blood sugar levels";
        if (n.contains("amlodipine") || n.contains("telmisartan") || n.contains("losartan")
                || n.contains("atorvastatin"))
            return "Blood pressure / cholesterol heart care";
        if (n.contains("montelukast") || n.contains("asthalin") || n.contains("cough") || n.contains("ambroxol"))
            return "Cough, asthma & breathing relief";
        if (n.contains("ondansetron") || n.contains("domperidone") || n.contains("ors") || n.contains("loperamide"))
            return "Nausea, vomiting, diarrhea & hydration";
        if (n.contains("vitamin") || n.contains("zinc") || n.contains("calcium") || n.contains("iron")
                || n.contains("folic"))
            return "Nutritional supplement & immunity support";
        return "General prescribed medication";
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name == null || name.trim().isEmpty())
            throw new IllegalArgumentException("Medicine name cannot be empty.");
        this.name = name.trim();
    }

    public String getBatchNo() {
        return batchNo;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        if (quantity < 0)
            throw new IllegalArgumentException("Quantity cannot be negative.");
        this.quantity = quantity;
    }

    public LocalDate getManufactureDate() {
        return manufactureDate;
    }

    public void setManufactureDate(LocalDate manufactureDate) {
        if (manufactureDate == null || !this.expiryDate.isAfter(manufactureDate))
            throw new IllegalArgumentException("Manufacture date must be before expiry date.");
        this.manufactureDate = manufactureDate;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public void setExpiryDate(LocalDate expiryDate) {
        if (expiryDate == null || !expiryDate.isAfter(this.manufactureDate))
            throw new IllegalArgumentException("Expiry date must be after manufacture date.");
        this.expiryDate = expiryDate;
    }

    public String getPurpose() {
        return purpose;
    }

    public void setPurpose(String purpose) {
        this.purpose = (purpose == null || purpose.trim().isEmpty()) ? detectPurpose(this.name) : purpose.trim();
    }

    public String toFileRecord() {
        return name.replace("|", " ") + "|" + batchNo.replace("|", " ") + "|" + quantity + "|" +
                manufactureDate.format(DATE_FORMAT) + "|" + expiryDate.format(DATE_FORMAT) + "|" +
                purpose.replace("|", " ");
    }

    public static Medicine fromFileRecord(String line) {
        String[] parts = line.split("\\|");
        if (parts.length < 5 || parts.length > 6)
            throw new IllegalArgumentException("Corrupted record: " + line);
        String purpose = (parts.length == 6) ? parts[5] : null;
        return new Medicine(parts[0], parts[1], Integer.parseInt(parts[2]),
                LocalDate.parse(parts[3], DATE_FORMAT), LocalDate.parse(parts[4], DATE_FORMAT), purpose);
    }

    @Override
    public String toString() {
        return String.format("%-20s | %-12s | Qty: %-5d | Mfg: %s | Exp: %s | %s",
                name, batchNo, quantity, manufactureDate.format(DATE_FORMAT), expiryDate.format(DATE_FORMAT), purpose);
    }
}