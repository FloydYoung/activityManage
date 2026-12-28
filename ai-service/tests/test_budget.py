import pytest
from pydantic import ValidationError

from app.schemas.activity_plan import ActivityBudgetItem


def test_budget_amount_accepts_numbers_and_zero():
    assert ActivityBudgetItem(item="场地", quantity="1间", amount=0, note="").amount == 0
    assert ActivityBudgetItem(item="物料", quantity="1批", amount=100.0, note="").amount == 100.0
    assert ActivityBudgetItem(item="宣传", amount=200.50, note="").amount == 200.5


def test_budget_amount_accepts_unknown_null():
    assert ActivityBudgetItem(item="待确认项目", amount=None).amount is None


@pytest.mark.parametrize("bad", ["]}]],", "abc", "-1", "100"])
def test_budget_amount_rejects_invalid_strings(bad):
    with pytest.raises(ValidationError):
        ActivityBudgetItem(item="场地", amount=bad, note="")


def test_quantity_placeholder_is_rejected():
    for bad in ["quantity", "#{1}", "{{1}}", "string", ":"]:
        with pytest.raises(ValidationError):
            ActivityBudgetItem(item="场地", quantity=bad, amount=0)


def test_budget_item_name_cannot_be_empty():
    with pytest.raises(ValidationError):
        ActivityBudgetItem(item="", amount=0)


def test_multiple_budget_items_keep_structure():
    items = [
        ActivityBudgetItem(item="场地", quantity="1间", amount=0, note="校内教室"),
        ActivityBudgetItem(item="物料", quantity="2批", amount=200.50, note="横幅"),
        ActivityBudgetItem(item="待确认", amount=None, note="需询价"),
    ]
    assert [item.amount for item in items] == [0, 200.5, None]
