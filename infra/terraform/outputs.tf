output "public_ip" {
  description = "Static public IP of the deployment."
  value       = aws_eip.certiverify.public_ip
}

output "gateway_url" {
  description = "Base URL of the API gateway (the working, accessible deployment URL)."
  value       = "http://${aws_eip.certiverify.public_ip}:8080"
}

output "swagger_ui" {
  description = "Interactive API documentation."
  value       = "http://${aws_eip.certiverify.public_ip}:8080/swagger-ui.html"
}

output "verify_example" {
  description = "Public verification endpoint (replace <certificateId>)."
  value       = "http://${aws_eip.certiverify.public_ip}:8080/api/verify/<certificateId>"
}

output "bootstrap_log_hint" {
  description = "Where to look if the site is not up after ~10 minutes (needs SSH)."
  value       = "ssh ec2-user@${aws_eip.certiverify.public_ip} 'sudo tail -f /var/log/certiverify-bootstrap.log'"
}
