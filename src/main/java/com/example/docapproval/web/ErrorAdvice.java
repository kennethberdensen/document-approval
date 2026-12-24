package com.example.docapproval.web;

import com.example.docapproval.service.WorkflowException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.support.RequestContextUtils;
import org.springframework.web.servlet.view.json.MappingJackson2JsonView;

import java.util.Map;

@ControllerAdvice
public class ErrorAdvice {

    @ExceptionHandler(WorkflowException.class)
    public ModelAndView handle(WorkflowException e, HttpServletRequest request, HttpServletResponse response) {
        String accept = String.valueOf(request.getHeader(HttpHeaders.ACCEPT));
        if (accept.contains("application/json")) {
            response.setStatus(e.getStatus());
            ModelAndView json = new ModelAndView(new MappingJackson2JsonView());
            json.addObject("message", e.getMessage());
            return json;
        }
        // A refused action on a request goes back to that request with the reason shown.
        String[] path = request.getRequestURI().split("/");
        if (request.getMethod().equals("POST") && e.getStatus() != 404 && path.length > 3) {
            FlashMap flash = RequestContextUtils.getOutputFlashMap(request);
            flash.put("error", e.getMessage());
            return new ModelAndView("redirect:/requests/" + path[2]);
        }
        response.setStatus(e.getStatus());
        return new ModelAndView("problem", Map.of("status", e.getStatus(), "message", e.getMessage()));
    }
}
