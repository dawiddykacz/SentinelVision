package pk.computer.vision.backend.dto;

public class PdfReportRequest {
    private String trendsChart;
    private String monthlyChart;
    private String yearlyChart;
    private String statusChart;
    private String typeChart;

    public String getTrendsChart() { return trendsChart; }
    public void setTrendsChart(String trendsChart) { this.trendsChart = trendsChart; }

    public String getMonthlyChart() { return monthlyChart; }
    public void setMonthlyChart(String monthlyChart) { this.monthlyChart = monthlyChart; }

    public String getYearlyChart() { return yearlyChart; }
    public void setYearlyChart(String yearlyChart) { this.yearlyChart = yearlyChart; }

    public String getStatusChart() { return statusChart; }
    public void setStatusChart(String statusChart) { this.statusChart = statusChart; }

    public String getTypeChart() { return typeChart; }
    public void setTypeChart(String typeChart) { this.typeChart = typeChart; }
}