import java.io.*;
import java.time.LocalDate;
import java.util.*;

public class MedicineService {
    private final List<Medicine> medicines;
    private final String storageFilePath;

    public MedicineService(String storageFilePath) {
        this.medicines = new ArrayList<>();
        this.storageFilePath = storageFilePath;
        loadFromFile();
    }

    public synchronized void addMedicine(Medicine medicine) {
        if (findByBatchNo(medicine.getBatchNo()) != null)
            throw new IllegalArgumentException(
                    "A medicine with Batch No '" + medicine.getBatchNo() + "' already exists.");
        medicines.add(medicine);
        saveToFile();
    }

    public synchronized List<Medicine> getAllMedicines() {
        return Collections.unmodifiableList(new ArrayList<>(medicines));
    }

    public synchronized Medicine findByBatchNo(String batchNo) {
        for (Medicine m : medicines) {
            if (m.getBatchNo().equalsIgnoreCase(batchNo.trim()))
                return m;
        }
        return null;
    }

    public synchronized List<Medicine> searchMedicines(String keyword) {
        List<Medicine> results = new ArrayList<>();
        String query = keyword.trim().toLowerCase();
        for (Medicine m : medicines) {
            if (m.getName().toLowerCase().contains(query) ||
                    m.getBatchNo().toLowerCase().contains(query) ||
                    m.getPurpose().toLowerCase().contains(query))
                results.add(m);
        }
        return results;
    }

    public synchronized void updateMedicine(String batchNo, String newName, Integer newQuantity,
            LocalDate newMfgDate, LocalDate newExpDate) {
        updateMedicine(batchNo, newName, newQuantity, newMfgDate, newExpDate, null);
    }

    public synchronized void updateMedicine(String batchNo, String newName, Integer newQuantity,
            LocalDate newMfgDate, LocalDate newExpDate, String newPurpose) {
        Medicine med = findByBatchNo(batchNo);
        if (med == null)
            throw new IllegalArgumentException("Medicine with Batch No '" + batchNo + "' not found.");

        LocalDate effectiveMfg = (newMfgDate != null) ? newMfgDate : med.getManufactureDate();
        LocalDate effectiveExp = (newExpDate != null) ? newExpDate : med.getExpiryDate();
        if (!effectiveExp.isAfter(effectiveMfg))
            throw new IllegalArgumentException("Expiry date must be after manufacture date.");

        if (newName != null && !newName.trim().isEmpty())
            med.setName(newName);
        if (newQuantity != null)
            med.setQuantity(newQuantity);
        if (newMfgDate != null && newExpDate != null) {
            if (newExpDate.isAfter(med.getManufactureDate())) {
                med.setExpiryDate(newExpDate);
                med.setManufactureDate(newMfgDate);
            } else {
                med.setManufactureDate(newMfgDate);
                med.setExpiryDate(newExpDate);
            }
        } else if (newMfgDate != null)
            med.setManufactureDate(newMfgDate);
        else if (newExpDate != null)
            med.setExpiryDate(newExpDate);

        if (newPurpose != null)
            med.setPurpose(newPurpose);
        saveToFile();
    }

    public synchronized boolean deleteMedicine(String batchNo) {
        Medicine med = findByBatchNo(batchNo);
        if (med != null) {
            medicines.remove(med);
            saveToFile();
            return true;
        }
        return false;
    }

    private void loadFromFile() {
        File file = new File(storageFilePath);
        if (!file.exists())
            return;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    try {
                        medicines.add(Medicine.fromFileRecord(line));
                    } catch (Exception e) {
                        System.err.println("Skipping invalid record: " + e.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Error loading file: " + e.getMessage());
        }
    }

    private void saveToFile() {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(storageFilePath))) {
            for (Medicine m : medicines) {
                writer.write(m.toFileRecord());
                writer.newLine();
            }
        } catch (IOException e) {
            System.err.println("Error saving file: " + e.getMessage());
        }
    }
}