import { SNSClient, PublishCommand } from "@aws-sdk/client-sns";

const sns = new SNSClient({ region: process.env.AWS_REGION || "ap-south-1" });

export const handler = async (event) => {
  const { toPhoneE164, body, category, correlationId } = event ?? {};
  if (!toPhoneE164 || !body) {
    throw new Error("Missing required fields: toPhoneE164 and body");
  }

  const attributes = {
    "AWS.SNS.SMS.SMSType": {
      DataType: "String",
      StringValue: "Transactional",
    },
  };
  if (process.env.AWS_SNS_SENDER_ID) {
    attributes["AWS.SNS.SMS.SenderID"] = {
      DataType: "String",
      StringValue: process.env.AWS_SNS_SENDER_ID,
    };
  }

  const res = await sns.send(
    new PublishCommand({
      PhoneNumber: toPhoneE164,
      Message: body,
      MessageAttributes: attributes,
    })
  );

  console.log(
    JSON.stringify({
      event: "ROUTIQ_LAMBDA_SMS_SENT",
      category: category || "UNKNOWN",
      correlationId: correlationId || "",
      messageId: res.MessageId,
    })
  );

  return {
    status: "SENT",
    messageId: res.MessageId ?? null,
  };
};
