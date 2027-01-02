package ru.absurdity;

import java.util.ArrayList;
import java.util.List;

/** То, что сервер показывает на экране. Передаётся как JSON. */
public class PhoneData {
    public int cash;
    public int account;
    public int debt;
    public int wanted;
    public int reputation;
    public int bizType = -1;
    public int bizLevel;
    public int bizTill;
    public boolean bizBroken;
    public int bizX, bizY, bizZ;
    public int bizStock;
    public int bizPrice;
    public int bizStaff;
    public int bizSales;
    public int bizRevenue;
    public int bizLastRevenue;
    public int bizLastCosts;
    public boolean house;
    public int houseX, houseY, houseZ;
    public String job = "";
    public List<String> messages = new ArrayList<>();
    public List<String> board = new ArrayList<>();
    public List<String> players = new ArrayList<>();
}
