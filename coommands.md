garyboriskin@Garys-MacBook-Air spring-pipeline % aws configure list
NAME       : VALUE                    : TYPE             : LOCATION
profile    : <not set>                : None             : None
access_key : ****************NUZV     : shared-credentials-file :
secret_key : ****************tuTt     : shared-credentials-file :
region     : us-east-2                : config-file      : ~/.aws/config
garyboriskin@Garys-MacBook-Air spring-pipeline % aws sts get-caller-identity

aws: [ERROR]: An error occurred (InvalidClientTokenId) when calling the GetCallerIdentity operation: The security token included in the request is invalid.

Thanks — this output is very clear, and we can fix it quickly.
Plan: reset the bad default AWS CLI auth source, then re-auth with either access keys or SSO, and verify with STS.
Checklist:
Confirmed current failure source (InvalidClientTokenId)
Remove/replace stale default credentials
Re-authenticate with the intended method (aws configure or aws sso login)
Re-run identity check and retry IAM command
Your aws configure list shows:
profile: <not set> (you’re using default profile)
keys are coming from shared-credentials-file
STS fails with invalid token
So the default credentials in ~/.aws/credentials are stale/invalid.
Run this exact recovery flow:
# 1) Inspect configured profiles
aws configure list-profiles
garyboriskin@Garys-MacBook-Air spring-pipeline % aws configure list-profiles
default

# 2) Check default credentials section (safe-ish view)
aws configure get aws_access_key_id
garyboriskin@Garys-MacBook-Air spring-pipeline % aws configure get aws_access_key_id
AKIA4HACE5SXCHBMNUZV

aws configure get region
garyboriskin@Garys-MacBook-Air spring-pipeline % aws configure get region
us-east-2



# 3) Clear shell overrides (if any)
unset AWS_ACCESS_KEY_ID AWS_SECRET_ACCESS_KEY AWS_SESSION_TOKEN AWS_PROFILE AWS_DEFAULT_PROFILE

# 4A) If you want key-based auth for default profile, reconfigure:
aws configure
garyboriskin@Garys-MacBook-Air spring-pipeline % aws configure
AWS Access Key ID [****************NUZV]:
AWS Secret Access Key [****************tuTt]:
Default region name [us-east-2]:
Default output format [None]:

you should type new credentials for the first two lines.
If you press Enter there, it keeps the old invalid values.
Enter a new Access Key ID/Secret (not the old masked ones)
Verify with sts get-caller-identity
Retry create-login-profile
Open IAM user and create a new access key:
access key ID: <new-access-key-id>
secret access key: <new-secret-access-key>

Save the key pair immediately (secret is shown once)
Run aws configure and verify with STS

garyboriskin@Garys-MacBook-Air spring-pipeline % aws sts get-caller-identity
{
"UserId": "AIDAVTTAB62UBT2DVZVNL",
"Account": "385674770088",
"Arn": "arn:aws:iam::385674770088:user/bootstrap-admin"
}

Great — that confirms your AWS CLI auth is now working with arn:aws:iam::385674770088:user/bootstrap-admin.
Plan: finish console access setup, then secure the leaked key material from your notes.
Checklist:
CLI identity verified
Create/update login profile for console sign-in
Verify/attach needed IAM permissions
Rotate and remove exposed access key from coommands.md
Now run:
aws iam create-login-profile \
--user-name <username>> \
--password <password> \
--password-reset-required


# OR 4B) If you use SSO, configure and login with named profile:
aws configure sso --profile spring-pipeline-new
aws sso login --profile spring-pipeline-new

Then verify:
# key-based default path
aws sts get-caller-identity


Yes — here’s the fastest way in AWS Console.
Plan: create a permission set, attach AdministratorAccess, assign it to your user/group for the target account, then sign in with that role.
Checklist:
Create BootstrapAdmin permission set
Attach AdministratorAccess
Assign to user/group + account
Log in through IAM Identity Center portal and verify CLI identity
Open IAM Identity Center (from the management account or delegated admin account).
Go to Permission sets → Create permission set.
Choose Predefined permission set (or custom), select AdministratorAccess.
Set:
Name: BootstrapAdmin
Session duration: e.g. 8 hours
Create/save the permission set.
Go to AWS accounts.
Select the target AWS account (e.g. your new account).
Click Assign users or groups.
Pick the user/group.
Select permission set BootstrapAdmin.
Complete assignment.
Then sign in via the Identity Center portal URL and choose:
target account
role/permission set: BootstrapAdmin
Verify from terminal:
aws configure sso --profile spring-pipeline-new
aws sso login --profile spring-pipeline-new
aws sts get-caller-identity --profile spring-pipeline-new
If assignment is done but access still fails, check SCPs (they can still deny actions even with AdministratorAccess).

https://904306877765.signin.aws.amazon.com/console
aws configure sso --profile blank-canvas-sso

1) Confirm Jenkins principal ARN (in pipeline logs)

{
"UserId": "AROA3AMA22GUDOWMRRYO2:garyboriskin2@gmail.com",
"Account": "756721308072",
"Arn": "arn:aws:sts::756721308072:assumed-role/AWSReservedSSO_AccountFullAccessRolePermission_1fd4006ba0ed9094/garyboriskin2@gmail.com"
}

2) From an admin shell, grant that ARN access to the cluster
aws eks create-access-entry \
--cluster-name spring-boot-cluster \
--principal-arn "arn:aws:sts::756721308072:assumed-role/AWSReservedSSO_AccountFullAccessRolePermission_1fd4006ba0ed9094/garyboriskin2@gmail.com" \
--region us-east-1

aws eks create-access-entry \
--cluster-name spring-boot-cluster \
--principal-arn arn:aws:iam::756721308072:role/AWSReservedSSO_AccountFullAccessRolePermission_1fd4006ba0ed9094 \
--region us-east-1

Perfect — now we have it: Jenkins runs as arn:aws:iam::756721308072:user/GaryIAM.
Plan: grant EKS cluster access to GaryIAM, verify policy association, rerun Jenkins.
Checklist:
Create access entry for GaryIAM (if missing)
Associate cluster admin access policy
Verify attached policy
Re-run Jenkins deplo

aws eks create-access-entry \
--cluster-name spring-boot-cluster \
--principal-arn arn:aws:iam::756721308072:user/GaryIAM \
--region us-east-1

If it says already exists, continue.

aws eks associate-access-policy \
--cluster-name spring-boot-cluster \
--principal-arn arn:aws:iam::756721308072:user/GaryIAM \
--policy-arn arn:aws:eks::aws:cluster-access-policy/AmazonEKSClusterAdminPolicy \
--access-scope type=cluster \
--region us-east-1

Verify:
aws eks list-associated-access-policies \
--cluster-name spring-boot-cluster \
--principal-arn arn:aws:iam::756721308072:user/GaryIAM \
--region us-east-1