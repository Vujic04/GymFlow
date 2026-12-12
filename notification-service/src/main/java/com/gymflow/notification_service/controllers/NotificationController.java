package com.gymflow.notification_service.controllers;

import com.gymflow.notification_service.models.Notification;
import com.gymflow.notification_service.services.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/notification")
public class NotificationController {

    @Autowired
    private NotificationService notificationService;

    @GetMapping
    public ResponseEntity getAllNotifications() {
        try {
            List<Notification> notifications = notificationService.getAllNotifications();
            return ResponseEntity.ok(notifications);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/{notificationId}")
    public ResponseEntity getNotificationById(@PathVariable("notificationId") Long id) {
        try {
            Notification notification = notificationService.getNotificationById(id);
            return ResponseEntity.ok(notification);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/member/{memberId}")
    public ResponseEntity getNotificationsByMember(@PathVariable("memberId") Long memberId) {
        try {
            List<Notification> notifications = notificationService.getNotificationsByMember(memberId);
            return ResponseEntity.ok(notifications);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @DeleteMapping("/{notificationId}")
    public ResponseEntity deleteNotification(@PathVariable("notificationId") Long id) {
        try {
            notificationService.deleteNotification(id);
            return ResponseEntity.ok("Successfully deleted notification!");
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.NOT_FOUND);
        }
    }
}
