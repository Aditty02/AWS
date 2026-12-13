# Routiq AWS EC2 Ubuntu Deployment & Verification Guide

This guide deploys Routiq on **AWS EC2 (Ubuntu 24.04 LTS)** in `ap-south-1` (Mumbai) using PostgreSQL + PostGIS (on EC2 or Amazon RDS) alongside **Amazon SNS**, **Amazon S3**, **Amazon DynamoDB (TTL)**, and optional **AWS Lambda**.

---

## 1. Create AWS Services (Minimum 2 Required — Recommended All 3)

### A. Amazon S3 Bucket (Avatar & Vehicle Docs)
1. Create private bucket `routiq-media-<your-unique-suffix>` in `ap-south-1` (Block all public access = ON).
2. Apply CORS from `deploy/aws/s3-cors.json` (replace `YOUR_DOMAIN_OR_EC2_URL`).

### B. Amazon DynamoDB Table (Rate-Limits & Heatmap Cache)
Create table **`routiq_ephemeral_cache`**:
- Partition key: `pk` (`String`)
- Billing mode: `On-demand`
- Enable **Time to Live (TTL)** on attribute name: `ttl_epoch`

### C. Amazon SNS (SMS Trip Pass & Safe-Arrival Alerts)
- Ensure EC2 IAM Role includes `sns:Publish` (`deploy/aws/iam-ec2-policy.json`).
- If your AWS SNS SMS account is in Sandbox mode, verify your test phone numbers (`+91...`) under **Amazon SNS → Text messaging (SMS) → Sandbox destination phone numbers** (note: live Indian DLT Sender IDs require TRAI registration when exiting sandbox).

### D. Optional AWS Lambda Dispatcher (`deploy/aws/lambda/sms-dispatcher`)
If you prefer serverless SMS dispatch (`ROUTIQ_SMS_PROVIDER=aws-lambda`):
1. Zip `index.mjs` + `package.json` inside `deploy/aws/lambda/sms-dispatcher`.
2. Deploy to AWS Lambda (Node.js 20/22 runtime) with an execution role allowing `sns:Publish`.
3. Set `AWS_LAMBDA_SMS_FUNCTION=routiq-sms-dispatcher`.

---

## 2. Launch EC2 Ubuntu & Attach IAM Role
- Instance type: **`t3.medium` (4 GB RAM)** recommended for building & running Java 21 + Next.js + PostGIS on one box (`t3.small` works if built in CI).
- Security Group inbound rules:
  - `22` (SSH — your IP only)
  - `80` (HTTP)
  - `443` (HTTPS)
  - Keep `3000`, `8080`, `5432` **closed** publicly (`SERVER_ADDRESS=127.0.0.1` binds loopback only).
- Attach an IAM Instance Profile containing `deploy/aws/iam-ec2-policy.json` (update bucket ARN and account ID).

---

## 3. Configure `/etc/routiq/routiq.env` & Deploy
SSH into EC2:
```bash
git clone https://github.com/Aditty02/AWS.git /opt/routiq
bash /opt/routiq/routiq-blueprint/deploy/aws/scripts/bootstrap-ubuntu.sh
```

Create `/etc/routiq/routiq.env`:
```env
SERVER_ADDRESS=127.0.0.1
PORT=8080

SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/routiq
SPRING_DATASOURCE_USERNAME=routiq
SPRING_DATASOURCE_PASSWORD=CHANGE_THIS_DB_PASSWORD

ROUTIQ_FIREBASE_ENABLED=true
FIREBASE_PROJECT_ID=your-firebase-project-id
FIREBASE_SERVICE_ACCOUNT_JSON_BASE64=your-base64-service-account-json
ROUTIQ_ALLOWED_EMAIL_DOMAINS=kiit.ac.in

MAPBOX_SERVER_TOKEN=sk.your_mapbox_server_token
NEXT_PUBLIC_API_BASE_URL=https://your-domain-or-ec2/api/v1
NEXT_PUBLIC_FIREBASE_API_KEY=your_web_api_key
NEXT_PUBLIC_FIREBASE_AUTH_DOMAIN=your-project.firebaseapp.com
NEXT_PUBLIC_FIREBASE_PROJECT_ID=your-firebase-project-id
NEXT_PUBLIC_MAPBOX_PUBLIC_TOKEN=pk.your_mapbox_public_token
ROUTIQ_CORS_ALLOWED_ORIGINS=https://your-domain-or-ec2

ROUTIQ_LOCATION_RETENTION_HOURS=24
ROUTIQ_HEATMAP_MIN_BUCKET_COUNT=5
ROUTIQ_COST_SHARE_PER_KM_INR=6.0
ROUTIQ_FUEL_SAVED_L_PER_KM=0.065
ROUTIQ_ROUTE_DEVIATION_CORRIDOR_M=150.0
ROUTIQ_ROUTE_DEVIATION_CONSECUTIVE=3

# Switch local -> AWS adapters:
ROUTIQ_SMS_PROVIDER=aws-sns
ROUTIQ_SMS_OTP_HMAC_SECRET=REPLACE_WITH_64_CHAR_RANDOM_SECRET
ROUTIQ_STORAGE_PROVIDER=aws-s3
ROUTIQ_CACHE_PROVIDER=aws-dynamodb
AWS_REGION=ap-south-1
AWS_S3_BUCKET=routiq-media-your-suffix
AWS_DYNAMODB_CACHE_TABLE=routiq_ephemeral_cache
AWS_SNS_SENDER_ID=ROUTIQ
```

Install Nginx site + HTTPS TLS and deploy:
```bash
sudo cp /opt/routiq/routiq-blueprint/deploy/aws/nginx-routiq.conf /etc/nginx/sites-available/routiq
sudo ln -sf /etc/nginx/sites-available/routiq /etc/nginx/sites-enabled/routiq
sudo rm -f /etc/nginx/sites-enabled/default
sudo certbot --nginx -d your-domain.example.com   # when using a custom domain

bash /opt/routiq/routiq-blueprint/deploy/aws/scripts/deploy-ubuntu.sh
```

---

## 4. Verify Live Deployment ("Real Test")
Run the live smoke verification on EC2 (pass a live Firebase ID token as arg 2 to verify S3 presign + auth):
```bash
bash /opt/routiq/routiq-blueprint/deploy/aws/scripts/smoke-test-live.sh https://your-domain.example.com "$FIREBASE_ID_TOKEN"
```
Verify in `/api/v1/health` JSON:
- `"smsProvider": "aws-sns"` (or `"aws-lambda"`)
- `"storageProvider": "aws-s3"`
- `"cacheProvider": "aws-dynamodb"`
