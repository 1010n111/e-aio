package com.eaio.audit.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@ConfigurationProperties(prefix = "eaio.audit")
@Component
public class AuditProperties {
    private Hash hash = new Hash();
    private Verify verify = new Verify();
    private Export export = new Export();
    private Proof proof = new Proof();
    private Retention retention = new Retention();
    private Alert alert = new Alert();
    private Pii pii = new Pii();
    private Archive archive = new Archive();
    private Chain chain = new Chain();
    private Queue queue = new Queue();
    private Write write = new Write();
    private Capture capture = new Capture();
    private String overflowDir = "./data/audit-overflow";

    public Hash getHash() {
        return hash;
    }

    public Verify getVerify() {
        return verify;
    }

    public Export getExport() {
        return export;
    }

    public Proof getProof() {
        return proof;
    }

    public Retention getRetention() {
        return retention;
    }

    public Alert getAlert() {
        return alert;
    }

    public Pii getPii() {
        return pii;
    }

    public Archive getArchive() {
        return archive;
    }

    public Chain getChain() {
        return chain;
    }

    public Queue getQueue() {
        return queue;
    }

    public Write getWrite() {
        return write;
    }

    public Capture getCapture() {
        return capture;
    }

    public String getOverflowDir() {
        return overflowDir;
    }

    public void setOverflowDir(String overflowDir) {
        this.overflowDir = overflowDir;
    }

    public static class Hash {
        private String algo = "SHA-256";

        public String getAlgo() {
            return algo;
        }

        public void setAlgo(String algo) {
            this.algo = algo;
        }
    }

    public static class Verify {
        private int maxRows = 500000;
        private int batchSize = 1000;
        private boolean alertOnFail = true;

        public int getMaxRows() {
            return maxRows;
        }

        public void setMaxRows(int maxRows) {
            this.maxRows = maxRows;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public boolean isAlertOnFail() {
            return alertOnFail;
        }

        public void setAlertOnFail(boolean alertOnFail) {
            this.alertOnFail = alertOnFail;
        }
    }

    public static class Export {
        private int maxRows = 100000;
        private String dir = "./data/audit-export";

        public int getMaxRows() {
            return maxRows;
        }

        public void setMaxRows(int maxRows) {
            this.maxRows = maxRows;
        }

        public String getDir() {
            return dir;
        }

        public void setDir(String dir) {
            this.dir = dir;
        }
    }

    public static class Proof {
        private String dir = "./data/audit-proof";
        private int maxDays = 90;

        public String getDir() {
            return dir;
        }

        public void setDir(String dir) {
            this.dir = dir;
        }

        public int getMaxDays() {
            return maxDays;
        }

        public void setMaxDays(int maxDays) {
            this.maxDays = maxDays;
        }
    }

    public static class Retention {
        private int eventDays = 3650;
        private int archiveDays = 30;
        private int loginLogDays = 180;
        private int partitionAheadMonths = 3;
        private int onlineMonths = 12;
        private int archiveYears = 10;

        public int getEventDays() {
            return eventDays;
        }

        public void setEventDays(int eventDays) {
            this.eventDays = eventDays;
        }

        public int getArchiveDays() {
            return archiveDays;
        }

        public void setArchiveDays(int archiveDays) {
            this.archiveDays = archiveDays;
        }

        public int getLoginLogDays() {
            return loginLogDays;
        }

        public void setLoginLogDays(int loginLogDays) {
            this.loginLogDays = loginLogDays;
        }

        public int getPartitionAheadMonths() {
            return partitionAheadMonths;
        }

        public void setPartitionAheadMonths(int partitionAheadMonths) {
            this.partitionAheadMonths = partitionAheadMonths;
        }

        public int getOnlineMonths() {
            return onlineMonths;
        }

        public void setOnlineMonths(int onlineMonths) {
            this.onlineMonths = onlineMonths;
        }

        public int getArchiveYears() {
            return archiveYears;
        }

        public void setArchiveYears(int archiveYears) {
            this.archiveYears = archiveYears;
        }
    }

    public static class Alert {
        private boolean enabled = true;
        private int maxPerMinute = 60;
        private int maxRules = 200;
        private List<Long> notifyUserIds = new ArrayList<>();

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getMaxPerMinute() {
            return maxPerMinute;
        }

        public void setMaxPerMinute(int maxPerMinute) {
            this.maxPerMinute = maxPerMinute;
        }

        public int getMaxRules() {
            return maxRules;
        }

        public void setMaxRules(int maxRules) {
            this.maxRules = maxRules;
        }

        public List<Long> getNotifyUserIds() {
            return notifyUserIds;
        }

        public void setNotifyUserIds(List<Long> notifyUserIds) {
            this.notifyUserIds = notifyUserIds == null ? new ArrayList<>() : notifyUserIds;
        }
    }

    public static class Pii {
        private List<String> list = new ArrayList<>();

        public List<String> getList() {
            return list;
        }

        public void setList(List<String> list) {
            this.list = list;
        }
    }

    public static class Archive {
        private boolean enabled = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    public static class Chain {
        private String event = "GLOBAL";
        private String login = "LOGIN:GLOBAL";
        private String perm = "PERM:GLOBAL";
        private String fin = "FIN:GLOBAL";

        public String getEvent() {
            return event;
        }

        public void setEvent(String event) {
            this.event = event;
        }

        public String getLogin() {
            return login;
        }

        public void setLogin(String login) {
            this.login = login;
        }

        public String getPerm() {
            return perm;
        }

        public void setPerm(String perm) {
            this.perm = perm;
        }

        public String getFin() {
            return fin;
        }

        public void setFin(String fin) {
            this.fin = fin;
        }
    }

    public static class Queue {
        private int capacity = 10000;

        public int getCapacity() {
            return capacity;
        }

        public void setCapacity(int capacity) {
            this.capacity = capacity;
        }
    }

    public static class Write {
        private int batchSize = 500;
        private int maxAttempts = 3;

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }
    }

    public static class Capture {
        private List<String> readPaths = new ArrayList<>();

        public List<String> getReadPaths() {
            return readPaths;
        }

        public void setReadPaths(List<String> readPaths) {
            this.readPaths = readPaths == null ? new ArrayList<>() : readPaths;
        }
    }
}
