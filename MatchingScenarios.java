import com.jobskills.service.MatchingEngine;
import com.jobskills.model.JobPost;
import com.jobskills.model.JobSeekerProfile;
import com.jobskills.model.enums.EmploymentType;
import com.jobskills.model.enums.Municipality;
import com.jobskills.dto.MatchResultDto;
import com.jobskills.dto.MatchCriterionDto;
import java.math.BigDecimal;

public class MatchingScenarios {

    static JobSeekerProfile seeker(String skills, String work, Municipality mun, String brgy,
                                   EmploymentType pref, Integer salMin, Integer salMax) {
        JobSeekerProfile s = new JobSeekerProfile();
        s.setSkills(skills);
        s.setWorkExperience(work);
        s.setMunicipality(mun);
        s.setBarangay(brgy);
        s.setEmploymentTypePreference(pref);
        if (salMin != null) s.setExpectedSalaryMin(BigDecimal.valueOf(salMin));
        if (salMax != null) s.setExpectedSalaryMax(BigDecimal.valueOf(salMax));
        return s;
    }

    static JobPost job(String skills, Municipality mun, String brgy, EmploymentType type,
                       Integer salMin, Integer salMax, String exp) {
        JobPost j = new JobPost();
        j.setJobTitle("Scenario job");
        j.setRequiredSkills(skills);
        j.setMunicipality(mun);
        j.setBarangay(brgy);
        j.setEmploymentType(type);
        if (salMin != null) j.setSalaryMin(BigDecimal.valueOf(salMin));
        if (salMax != null) j.setSalaryMax(BigDecimal.valueOf(salMax));
        j.setExperienceRequirement(exp);
        return j;
    }

    static void run(String id, String name, JobSeekerProfile s, JobPost j, double expected, String band) {
        MatchingEngine engine = new MatchingEngine();
        MatchResultDto r = engine.calculateMatch(s, j);
        boolean pass = Math.abs(r.getOverallMatch() - expected) <= 0.051
            && (band == null || band.equals(r.getClassification()));
        StringBuilder crit = new StringBuilder();
        for (MatchCriterionDto c : r.getCriteria()) {
            crit.append(c.getKey()).append('=').append(c.getEarnedPoints()).append('/')
                .append(c.isApplicable() ? c.getWeight() : 0).append(' ');
        }
        System.out.printf("%s %s | expected=%.1f %s | actual=%.1f %s | applicable=%.1f complete=%s | %s%n",
            pass ? "PASS" : "FAIL", id, expected, band, r.getOverallMatch(), r.getClassification(),
            r.getApplicableWeight(), r.isComplete(), crit);
        if (!pass) failures++;
        total++;
    }

    static int failures = 0, total = 0;

    public static void main(String[] args) {
        JobSeekerProfile base = seeker("Cashiering, Customer Service, Inventory",
            "2 years as cashier", Municipality.DAET, "Borabod", EmploymentType.FULL_TIME, 12000, 18000);
        JobPost baseJob = job("Cashiering, Customer Service, Inventory", Municipality.DAET, "Borabod",
            EmploymentType.FULL_TIME, 14000, 16000, "2 years");

        run("M01", "everything matches, same barangay", base, baseJob, 100.0, "Excellent Match");

        run("M02", "2 of 3 skills, same barangay",
            base, job("Cashiering, Customer Service, Driving", Municipality.DAET, "Borabod",
                EmploymentType.FULL_TIME, 14000, 16000, "2 years"), 86.7, "Strong Match");

        run("M03", "0 of 3 skills",
            base, job("Welding, Driving, Plumbing", Municipality.DAET, "Borabod",
                EmploymentType.FULL_TIME, 14000, 16000, "2 years"), 60.0, "Good Match");

        run("M04", "same municipality, different barangay",
            base, job("Cashiering, Customer Service, Inventory", Municipality.DAET, "Barangay III",
                EmploymentType.FULL_TIME, 14000, 16000, "2 years"), 95.0, "Excellent Match");

        JobSeekerProfile basud = seeker("Cashiering", "2 years", Municipality.BASUD, "Angas",
            EmploymentType.FULL_TIME, 12000, 18000);
        run("M05", "bordering municipality (Basud -> Daet), 1 of 3 skills",
            basud, baseJob, 13.3 + 12.5 + 15 + 10 + 10, "Good Match");

        run("M06", "non-adjacent partner set (Basud seeker, Labo job) 0 skills",
            seeker("Welding", "2 years", Municipality.BASUD, "Angas", EmploymentType.FULL_TIME, 12000, 18000),
            job("Cashiering, Customer Service, Inventory", Municipality.LABO, "Talobatib",
                EmploymentType.FULL_TIME, 14000, 16000, "2 years"), 0 + 2.5 + 15 + 10 + 10, "Low Match");

        run("M07", "job lists no skills -> skills out of denominator",
            base, job(null, Municipality.DAET, "Borabod", EmploymentType.FULL_TIME, 14000, 16000, "2 years"),
            100.0, "Excellent Match");

        run("M08", "no salary and no employment preference -> both out",
            seeker("Cashiering, Customer Service, Inventory", "2 years as cashier",
                Municipality.DAET, "Borabod", null, null, null),
            job("Cashiering, Customer Service, Inventory", Municipality.DAET, "Borabod",
                EmploymentType.FULL_TIME, null, null, "2 years"), 100.0, "Excellent Match");

        run("M09", "1 year recorded against 2-year minimum",
            seeker("Cashiering, Customer Service, Inventory", "1 year as cashier",
                Municipality.DAET, "Borabod", EmploymentType.FULL_TIME, 12000, 18000),
            baseJob, 40 + 25 + 15 + 5 + 10, "Excellent Match");

        run("M10", "job salary maximum below seeker minimum",
            base, job("Cashiering, Customer Service, Inventory", Municipality.DAET, "Borabod",
                EmploymentType.FULL_TIME, 8000, 10000, "2 years"), 40 + 25 + 15 + 10 + 0, "Excellent Match");

        run("M11", "full-time preference against temporary job",
            base, job("Cashiering, Customer Service, Inventory", Municipality.DAET, "Borabod",
                EmploymentType.TEMPORARY, 14000, 16000, "2 years"), 40 + 25 + 0 + 10 + 10, "Strong Match");

        run("M12", "partial salary overlap (2000 of a 4000 span = 75% criterion)",
            base, job("Cashiering, Customer Service, Inventory", Municipality.DAET, "Borabod",
                EmploymentType.FULL_TIME, 10000, 14000, "2 years"), 40 + 25 + 15 + 10 + 7.5, "Excellent Match");

        run("M13", "job has no municipality -> location out",
            base, job("Cashiering, Customer Service, Inventory", null, null,
                EmploymentType.FULL_TIME, 14000, 16000, "2 years"), 100.0, "Excellent Match");

        run("M14", "no experience required, seeker has none",
            seeker("Cashiering, Customer Service, Inventory", null, Municipality.DAET, "Borabod",
                EmploymentType.FULL_TIME, 12000, 18000),
            job("Cashiering, Customer Service, Inventory", Municipality.DAET, "Borabod",
                EmploymentType.FULL_TIME, 14000, 16000, "No experience required"), 100.0, "Excellent Match");

        // determinism: 50 independent engines
        java.util.Set<Double> scores = new java.util.HashSet<>();
        for (int i = 0; i < 50; i++) {
            scores.add(new MatchingEngine().calculateMatch(base, baseJob).getOverallMatch());
        }
        boolean det = scores.size() == 1;
        System.out.printf("%s M15 determinism | expected=1 distinct score | actual=%d distinct %s%n",
            det ? "PASS" : "FAIL", scores.size(), scores);
        if (!det) failures++;
        total++;

        System.out.printf("%nTOTAL %d PASS %d FAIL %d%n", total, total - failures, failures);
        if (failures > 0) System.exit(1);
    }
}
