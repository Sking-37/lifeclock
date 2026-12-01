package com.sking37.lifeclock;

import java.util.ArrayList;
import java.util.List;

public class Reminder {
    public String id = "";
    public String title = "";
    public String detail = "";
    public boolean showDetail = false;
    public String mode = "once";
    public String date = "";
    public int weekday = 0;
    public int monthDay = 1;
    public String time = "09:00";
    public List<String> times = new ArrayList<>();
    public String intensity = "low";
    public boolean enabled = true;
    public long createdAt = 0;
}
