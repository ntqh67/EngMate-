"""Grants or removes the `admin` custom claim that EngMate checks for content management (SRS FR14).

Usage (Application Default Credentials, no secrets in the repo):
    gcloud auth application-default login
    pip install firebase-admin
    python scripts/admin/set_admin.py --project <firebase-project-id> someone@example.com
    python scripts/admin/set_admin.py --project <firebase-project-id> --remove someone@example.com

The user sees the change after signing in again (the app refreshes the token on sign-in).
"""
import argparse


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('email')
    parser.add_argument('--project', required=True)
    parser.add_argument('--remove', action='store_true', help='take the admin role away')
    args = parser.parse_args()

    import firebase_admin
    from firebase_admin import auth

    firebase_admin.initialize_app(options={'projectId': args.project})
    user = auth.get_user_by_email(args.email)
    claims = dict(user.custom_claims or {})
    if args.remove:
        claims.pop('admin', None)
    else:
        claims['admin'] = True
    auth.set_custom_user_claims(user.uid, claims or None)
    print(f"{args.email}: admin={'admin' in claims}")


if __name__ == '__main__':
    main()
