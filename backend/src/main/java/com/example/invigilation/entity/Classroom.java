package com.example.invigilation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("classroom")
public class Classroom {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String name;
    private String campus;
    private String roomType;
    private String building;
    private String floorNo;
    private Integer capacity;
    private Integer seatCount;
    private Integer examSeatCount;
    private Integer needCount;
    private Boolean borrowable;
    private Boolean schedulable;
    private String usingDepartment;
    private String ownerDepartment;
    private String secondaryType;
    private String remark;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCampus() { return campus; }
    public void setCampus(String campus) { this.campus = campus; }
    public String getRoomType() { return roomType; }
    public void setRoomType(String roomType) { this.roomType = roomType; }
    public String getBuilding() { return building; }
    public void setBuilding(String building) { this.building = building; }
    public String getFloorNo() { return floorNo; }
    public void setFloorNo(String floorNo) { this.floorNo = floorNo; }
    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer capacity) { this.capacity = capacity; }
    public Integer getSeatCount() { return seatCount; }
    public void setSeatCount(Integer seatCount) { this.seatCount = seatCount; }
    public Integer getExamSeatCount() { return examSeatCount; }
    public void setExamSeatCount(Integer examSeatCount) { this.examSeatCount = examSeatCount; }
    public Integer getNeedCount() { return needCount; }
    public void setNeedCount(Integer needCount) { this.needCount = needCount; }
    public Boolean getBorrowable() { return borrowable; }
    public void setBorrowable(Boolean borrowable) { this.borrowable = borrowable; }
    public Boolean getSchedulable() { return schedulable; }
    public void setSchedulable(Boolean schedulable) { this.schedulable = schedulable; }
    public String getUsingDepartment() { return usingDepartment; }
    public void setUsingDepartment(String usingDepartment) { this.usingDepartment = usingDepartment; }
    public String getOwnerDepartment() { return ownerDepartment; }
    public void setOwnerDepartment(String ownerDepartment) { this.ownerDepartment = ownerDepartment; }
    public String getSecondaryType() { return secondaryType; }
    public void setSecondaryType(String secondaryType) { this.secondaryType = secondaryType; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
