"""Prepare private, individual Alpha emails locally. No network access."""

import argparse
import csv
import re
from datetime import date
from email.message import EmailMessage
from email.policy import SMTP
from pathlib import Path


def column(path, header, pattern):
    values, seen = [], set()
    with path.open(encoding="utf-8-sig", newline="") as src:
        rows = csv.reader(src, strict=True)
        if next(rows, None) != [header]:
            raise ValueError(f"Expected one column named {header}")
        for i, row in enumerate(rows, 2):
            value = row[0].strip() if len(row) == 1 else ""
            if not re.fullmatch(pattern, value) or value.casefold() in seen:
                raise ValueError(f"Invalid or duplicate {header} at row {i}")
            seen.add(value.casefold())
            values.append(value)
    if not values:
        raise ValueError(f"Empty {header} list")
    return values


def prepare(recipients, codes, deadline, output):
    repo = Path(__file__).resolve().parents[1]
    if any(path.resolve().is_relative_to(repo) for path in (recipients, codes, output)):
        raise ValueError("Keep private files outside the project")
    if deadline <= date.today():
        raise ValueError("Use a future redemption deadline")
    people = column(recipients, "email", r"[A-Za-z0-9_][A-Za-z0-9_.+'-]*@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+")
    tokens = column(codes, "code", r"[a-zA-Z0-9_-]+")
    if len(tokens) < len(people):
        raise ValueError("Not enough unique codes")
    output.mkdir(mode=0o700, exist_ok=False)
    with (output / "assignments.csv").open("x", encoding="utf-8", newline="") as dest:
        writer = csv.writer(dest)
        writer.writerow(["draft", "email", "link"])
        for i, (email, code) in enumerate(zip(people, tokens), 1):
            link = f"https://play.google.com/redeem?code={code}"
            name = f"{i:04}.eml"
            message = EmailMessage(policy=SMTP)
            message["To"] = email
            message["X-Unsent"] = "1"
            message["Subject"] = "Світлограф — довічний доступ за участь в альфа-тестуванні"
            message.set_content(f"""Дякую, що допомогли протестувати Світлограф!

Вам доступні всі теперішні й майбутні платні функції безкоштовно назавжди.

Оновіть Світлограф у Google Play. До {deadline:%d.%m.%Y} відкрийте це одноразове посилання та перевірте, що вибрали потрібний обліковий запис Google.

{link}

Підтвердьте безкоштовну активацію та одразу відкрийте застосунок. Якщо Google пропонує оплату, зупиніться й напишіть мені. Не пересилайте посилання іншим.

На новому телефоні встановіть Світлограф із Google Play з того самого облікового запису. За потреби натисніть «Відновити покупки» в гардеробі.

Якщо виникнуть питання, напишіть на viodance@gmail.com.
""")
            (output / name).write_bytes(message.as_bytes())
            writer.writerow([name, email, link])
    return len(people)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("recipients", type=Path)
    parser.add_argument("codes", type=Path)
    parser.add_argument("deadline", type=date.fromisoformat)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    print(f"Prepared {prepare(**vars(args))} local drafts. Nothing sent.")
